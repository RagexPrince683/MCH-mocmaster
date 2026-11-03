#version 120
uniform sampler2D vehicleColor, vehicleDepth;
uniform vec2 mcProjection, lodProjection;
varying vec2 uv;
void main() {
    vec4 color = texture2D(vehicleColor, uv);
    float depth = texture2D(vehicleDepth, uv).r;
    if (color.a < 0.0039 || depth >= 1.0) discard;
    float eyeZ = -lodProjection.y / (depth * 2.0 - 1.0 + lodProjection.x);
    gl_FragColor = color; // already premultiplied by the model pass
    // Leave far vehicles distinguishable from sky for shader-pack composites.
    gl_FragDepth = clamp((-mcProjection.x - mcProjection.y / eyeZ) * 0.5 + 0.5, 0.0, 0.99999994);
}
