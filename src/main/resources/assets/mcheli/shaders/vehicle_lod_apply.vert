#version 120
attribute vec3 lodPosition;
attribute vec2 lodUv;
varying vec2 uv;
void main() { gl_Position = vec4(lodPosition, 1.0); uv = lodUv; }
