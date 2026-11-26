#version 120

varying vec2 uv;
/* DRAWBUFFERS:2 */
const bool colortex1MipmapEnabled = true;
uniform sampler2D colortex1;

void main() {
    gl_FragData[0] = texture2DLod(colortex1, uv, 2.0);
}
