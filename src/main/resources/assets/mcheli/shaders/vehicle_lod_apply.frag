#version 120
uniform sampler2D vehicleColor, vehicleDepth, mcDepth;
uniform vec2 mcProjection, lodProjection;
varying vec2 uv;
void main() {
    vec4 color = texture2D(vehicleColor, uv);
    float depth = texture2D(vehicleDepth, uv).r;
    if (color.a < 0.0039) discard;
    gl_FragColor = color; // already premultiplied by the model pass
    if (depth >= 1.0) {
        // The model shader already checked scene depth. Keep that depth for glass-only pixels.
        gl_FragDepth = texture2D(mcDepth, uv).r;
    } else {
        float eyeZ = -lodProjection.y / (depth * 2.0 - 1.0 + lodProjection.x);
        // Leave far opaque vehicles distinguishable from sky for shader-pack composites.
        gl_FragDepth = clamp((-mcProjection.x - mcProjection.y / eyeZ) * 0.5 + 0.5, 0.0, 0.99999994);
    }
}
