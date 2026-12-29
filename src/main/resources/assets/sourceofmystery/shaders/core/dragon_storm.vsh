#version 150
in vec3 Position;
uniform vec3 Forward;
uniform vec3 Right;
uniform vec3 Up;
out vec3 eyeRay;
void main(){
    eyeRay=Forward+Position.x*Right+Position.y*Up;
    gl_Position=vec4(Position.xy,.999999,1.);
}
