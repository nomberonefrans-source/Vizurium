"""Compare BSL composite7 with eager and on-demand blur. Requires SDL3, NumPy and PyOpenGL."""
import argparse
import csv
import ctypes
import hashlib
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from OpenGL import GL
from OpenGL.GL.shaders import compileProgram, compileShader


def open_context(library):
    sdl = ctypes.CDLL(library)
    sdl.SDL_GetError.restype = ctypes.c_char_p
    sdl.SDL_CreateWindow.argtypes = [ctypes.c_char_p, ctypes.c_int, ctypes.c_int, ctypes.c_uint64]
    sdl.SDL_CreateWindow.restype = ctypes.c_void_p
    sdl.SDL_GL_CreateContext.argtypes = [ctypes.c_void_p]
    sdl.SDL_GL_CreateContext.restype = ctypes.c_void_p
    if not sdl.SDL_Init(0x20):
        raise RuntimeError(sdl.SDL_GetError())
    # Request a 4.3 core context for glCopyImageSubData and a hidden OpenGL window.
    for attribute, value in [(17, 4), (18, 3), (20, 1)]:
        sdl.SDL_GL_SetAttribute(attribute, value)
    window = sdl.SDL_CreateWindow(b"Vizurium TAA pixel check", 32, 32, 0x0A)
    if not window or not sdl.SDL_GL_CreateContext(window):
        raise RuntimeError(sdl.SDL_GetError())
    return sdl


def shader_sources(archive):
    with ZipFile(archive) as pack:
        raw = pack.read("shaders/lib/antialiasing/taa.glsl")
        program = pack.read("shaders/program/composite7.glsl").decode("ascii")
    if hashlib.sha256(raw).hexdigest() != "0aa98bcfcf941b070b4884edd28583fd7263bfbf0412b0128386a35a30334d16":
        raise ValueError("Expected the TAA library from BSL 10.1.8")
    original = raw.decode("ascii")
    candidate = original.replace("vec3 blur = GetBlurredColor(view);", "").replace(
        "color = blur;", "color = GetBlurredColor(view);")
    # These are the bytes returned by the mod for the verified archive.
    if hashlib.sha256(candidate.encode("ascii")).hexdigest() != "069296c69d96586faf2344a38316f6416d694244457ec62b821254755bc098f1":
        raise ValueError("Unexpected candidate source")
    fragment = program.split("#ifdef FSH", 1)[1].split("//Vertex Shader")[0].rsplit("#endif", 1)[0]
    return [fragment.replace('#include "/lib/antialiasing/taa.glsl"', lib) for lib in (original, candidate)]


def build_program(source, mode, selective):
    vertex = """#version 330 core
out vec2 texCoord;
void main() {
    texCoord = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
    gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);
}"""
    fragment = source.replace("texture2DLod", "textureLod").replace("texture2D", "texture")
    fragment = fragment.replace("varying", "in").replace("gl_FragData", "result")
    defines = "#define TAA\n#define LIGHT_SHAFT\n#define TAA_MODE " + str(mode) + "\n"
    if selective:
        defines += "#define TAA_SELECTIVE\n"
    fragment = "#version 330 core\n" + defines + "layout(location=0) out vec4 result[2];\n" + fragment
    return compileProgram(compileShader(vertex, GL.GL_VERTEX_SHADER), compileShader(fragment, GL.GL_FRAGMENT_SHADER))


def texture(data, internal_format):
    height, width = data.shape[:2]
    handle = GL.glGenTextures(1)
    GL.glBindTexture(GL.GL_TEXTURE_2D, handle)
    GL.glTexImage2D(GL.GL_TEXTURE_2D, 0, internal_format, width, height, 0, GL.GL_RGBA, GL.GL_FLOAT, data)
    for parameter in (GL.GL_TEXTURE_MIN_FILTER, GL.GL_TEXTURE_MAG_FILTER):
        GL.glTexParameteri(GL.GL_TEXTURE_2D, parameter, GL.GL_LINEAR)
    for parameter in (GL.GL_TEXTURE_WRAP_S, GL.GL_TEXTURE_WRAP_T):
        GL.glTexParameteri(GL.GL_TEXTURE_2D, parameter, GL.GL_CLAMP_TO_EDGE)
    return handle


def render_sequence(program, width, height, motion, inputs, targets, history):
    GL.glUseProgram(program)
    for i, name in enumerate(("colortex1", "colortex2", "depthtex1", "colortex3")):
        GL.glActiveTexture(GL.GL_TEXTURE0 + i)
        GL.glBindTexture(GL.GL_TEXTURE_2D, inputs[i])
        GL.glUniform1i(GL.glGetUniformLocation(program, name), i)
    GL.glUniform1f(GL.glGetUniformLocation(program, "viewWidth"), width)
    GL.glUniform1f(GL.glGetUniformLocation(program, "viewHeight"), height)
    for name in ("gbufferPreviousProjection", "gbufferProjectionInverse", "gbufferPreviousModelView", "gbufferModelViewInverse"):
        GL.glUniformMatrix4fv(GL.glGetUniformLocation(program, name), 1, False, np.eye(4, dtype=np.float32))
    GL.glActiveTexture(GL.GL_TEXTURE1)
    GL.glBindTexture(GL.GL_TEXTURE_2D, inputs[1])
    GL.glTexSubImage2D(GL.GL_TEXTURE_2D, 0, 0, 0, width, height, GL.GL_RGBA, GL.GL_FLOAT, history)
    result = []
    for frame in range(3):
        GL.glUniform1i(GL.glGetUniformLocation(program, "frameCounter"), 7 + frame)
        GL.glUniform3f(GL.glGetUniformLocation(program, "cameraPosition"), motion * (frame + 1), 0.0, 0.0)
        GL.glDrawArrays(GL.GL_TRIANGLES, 0, 3)
        hashes = []
        for i, (pixel_type, dtype) in enumerate(((GL.GL_UNSIGNED_BYTE, np.uint8), (GL.GL_UNSIGNED_SHORT, np.uint16))):
            GL.glReadBuffer(GL.GL_COLOR_ATTACHMENT0 + i)
            pixels = GL.glReadPixels(0, 0, width, height, GL.GL_RGBA, pixel_type)
            if np.frombuffer(pixels, dtype).std(dtype=np.float64) <= 1:
                raise AssertionError("Unexpected uniform test image")
            hashes.append(hashlib.sha256(pixels).hexdigest())
        result.append(hashes)
        GL.glCopyImageSubData(targets[1], GL.GL_TEXTURE_2D, 0, 0, 0, 0,
                              inputs[1], GL.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1)
    return result


def compare_size(sources, width, height):
    rng = np.random.default_rng(72)
    data = [rng.random((height, width, 4), dtype="float32") for _ in range(4)]
    data[1][:, :width // 3, 1:] = 0  # Empty history in a region of the first frame.
    data[3].fill(0)
    data[3][height // 2:, :, 2] = 1  # Selective-TAA mask.
    inputs = [texture(x, fmt) for x, fmt in zip(data, (GL.GL_RGB8, GL.GL_RGBA16, GL.GL_R32F, GL.GL_RGBA8))]
    targets = [texture(np.zeros_like(data[0]), fmt) for fmt in (GL.GL_RGB8, GL.GL_RGBA16)]
    framebuffer = GL.glGenFramebuffers(1)
    GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, framebuffer)
    for i, target in enumerate(targets):
        GL.glFramebufferTexture2D(GL.GL_FRAMEBUFFER, GL.GL_COLOR_ATTACHMENT0 + i, GL.GL_TEXTURE_2D, target, 0)
    GL.glDrawBuffers(2, [GL.GL_COLOR_ATTACHMENT0, GL.GL_COLOR_ATTACHMENT1])
    if GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER) != GL.GL_FRAMEBUFFER_COMPLETE:
        raise RuntimeError("Incomplete test framebuffer")
    GL.glViewport(0, 0, width, height)
    for mode in (0, 1):
        for selective in (False, True):
            programs = [build_program(source, mode, selective) for source in sources]
            for motion in (0.0, 0.016):
                reference, candidate = [render_sequence(p, width, height, motion, inputs, targets, data[1]) for p in programs]
                if reference != candidate:
                    raise AssertionError((width, height, mode, selective, motion))
                for frame, (before, after) in enumerate(zip(reference, candidate)):
                    yield [width, height, mode, int(selective), motion, frame, *before, *after]
            for program in programs:
                GL.glDeleteProgram(program)
    GL.glDeleteFramebuffers(1, [framebuffer])
    GL.glDeleteTextures(inputs + targets)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--sdl", required=True, help="Path to the SDL3 shared library")
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    sdl = open_context(args.sdl)
    try:
        print(GL.glGetString(GL.GL_RENDERER).decode())
        GL.glBindVertexArray(GL.glGenVertexArrays(1))
        sources = shader_sources(args.archive)
        rows = [row for w, h in [(256, 144), (421, 233)] for row in compare_size(sources, w, h)]
        with args.output.open("w", newline="") as output:
            writer = csv.writer(output, lineterminator="\n")
            writer.writerow(["width", "height", "taa_mode", "selective", "motion_step_x", "frame",
                             "original_color", "original_history", "lazy_color", "lazy_history"])
            writer.writerows(rows)
        print("Verified both attachments for", len(rows), "frames")
    finally:
        sdl.SDL_Quit()
