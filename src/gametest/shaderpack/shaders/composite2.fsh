#version 120

varying vec2 uv;
/* DRAWBUFFERS:0 */
const bool colortex1MipmapEnabled = true;
uniform sampler2D colortex1;
uniform sampler2D colortex2;

void main() {
    float red = texture2DLod(colortex1, uv, 3.0).r;
    float green = texture2D(colortex2, uv).g;
    float blue = texture2DLod(colortex1, uv, 1.0).b;
    gl_FragData[0] = vec4(red, green, blue, 1.0);
}
