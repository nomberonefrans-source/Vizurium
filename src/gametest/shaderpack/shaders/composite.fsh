#version 120

varying vec2 uv;
/* DRAWBUFFERS:1 */

void main() {
    vec3 pattern = fract(gl_FragCoord.xyx * vec3(0.23, 0.47, 0.36));
    gl_FragData[0] = vec4(pattern, 1.0);
}
