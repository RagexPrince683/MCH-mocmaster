#version 120
uniform sampler2D baseTexture, lightTexture, dhDepth, mcDepth;
uniform vec2 mcProjection, dhProjection;
uniform vec2 viewportSize;
uniform bool hasDh, dhZeroToOne, dhReverse;
uniform int alphaPass;
uniform float trackClip;
varying vec2 uv;
varying vec2 lightUv;
varying vec4 color;
varying float eyeZ, localX;
void main() {
    if (trackClip * localX < 0.0) discard;
    vec4 texel = texture2D(baseTexture, uv);
    if ((alphaPass == 1 && texel.a < 1.0) || (alphaPass == 2 && texel.a >= 1.0)) discard;
    vec4 c = texel * color;
    if (c.a < 0.0039) discard;
    vec2 screen = gl_FragCoord.xy / viewportSize;
    float mc = texture2D(mcDepth, screen).r;
    if (mc < 1.0) {
        float terrainZ = -mcProjection.y / (mc * 2.0 - 1.0 + mcProjection.x);
        if (-eyeZ > -terrainZ + 0.02) discard;
    }
    if (hasDh) {
        float dh = texture2D(dhDepth, screen).r;
        bool occupied = dhReverse ? dh > 0.0 : dh < 1.0;
        if (occupied) {
            float ndc = dhZeroToOne ? dh : dh * 2.0 - 1.0;
            float terrainZ = -dhProjection.y / (ndc + dhProjection.x);
            if (terrainZ < 0.0 && -eyeZ > -terrainZ + 0.5) discard;
        }
    }
    c.rgb *= texture2D(lightTexture, lightUv).rgb;
    gl_FragColor = c;
    // Hardware depth uses the extended projection: models occlude one another
    // and their own back surfaces even beyond Minecraft's original far plane.
}
