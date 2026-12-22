#version 150

in vec3 Position;

out vec2 texCoord;

// One rectangle over the whole picture; the corners come as 0 and 1.
void main() {
    gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.0, 1.0);
    texCoord = Position.xy;
}
