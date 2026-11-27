#version 120

varying vec2 uv;
/* DRAWBUFFERS:1 */
uniform sampler2D depthtex1;
uniform sampler2D colortex3;
const vec4 colortex3ClearColor = vec4(0.125, 0.25, 0.375, 1.0);

void main() {
    vec3 pattern = fract(gl_FragCoord.xyx * vec3(0.23, 0.47, 0.36));
    float depth = texture2D(depthtex1, uv).r;
    vec3 clearColor = texture2D(colortex3, uv).rgb;
    gl_FragData[0] = vec4(pattern * 0.5 + clearColor * 0.25 + depth * 0.25, 1.0);
}
