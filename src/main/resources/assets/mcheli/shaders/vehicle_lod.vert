#version 120
uniform mat4 modelView, projection;
uniform vec4 tint;
uniform vec2 lightCoord;
attribute vec3 lodPosition;
attribute vec2 lodUv;
varying vec2 uv;
varying vec2 lightUv;
varying vec4 color;
varying float eyeZ, localX;
void main() {
    vec4 eye = modelView * vec4(lodPosition, 1.0);
    eyeZ = eye.z;
    localX = lodPosition.x;
    gl_Position = projection * eye;
    uv = lodUv;
    lightUv = lightCoord;
    color = tint;
}
