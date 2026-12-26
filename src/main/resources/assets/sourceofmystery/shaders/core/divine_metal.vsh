#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec3 normal;
out vec3 eye;
out vec2 coin;
out vec4 surface;
void main(){
    vec4 p=ModelViewMat*vec4(Position,1);
    gl_Position=ProjMat*p;
    normal=mat3(ModelViewMat)*Normal;
    eye=-p.xyz;
    coin=UV0;
    surface=Color;
}
