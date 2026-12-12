#version 120

uniform sampler2D DiffuseSampler;
uniform sampler2D PrevSampler;

varying vec2 texCoord;
varying vec2 oneTexel;

uniform vec2 InSize;

uniform float Strength = 0.5;

// Each frame is a mix of the new picture and the last mixed one: what moves leaves a fading trail.
void main() {
    vec4 current = texture2D(DiffuseSampler, texCoord);
    vec4 previous = texture2D(PrevSampler, texCoord);
    gl_FragColor = vec4(mix(current.rgb, previous.rgb, Strength), 1.0);
}
