#version 150
#moj_import <fog.glsl>
uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec4 Params;
in float vertexDistance;
in vec4 tint;
in vec2 uv;
out vec4 fragColor;
void main(){
    vec4 tex=texture(Sampler0,uv);
    if(tex.a<.1)discard;
    vec4 color=tex*tint*ColorModulator;
    if(Params.x>=3.){
        color.rgb=tex.rgb*tint.rgb;
        if(Params.y<0.){
            color.a*=-Params.y;
            if(Params.x!=9.)color.rgb*=vec3(.72,.48,1.);
        }else if(Params.y>0.)color.rgb=mix(color.rgb,vec3(1.,.15,.21),.32);
    }
    fragColor=linear_fog(color,vertexDistance,FogStart,FogEnd,FogColor);
}