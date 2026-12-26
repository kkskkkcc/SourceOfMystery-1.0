#version 150
uniform sampler2D Sampler0;
uniform vec2 Clock;
in vec3 normal;
in vec3 eye;
in vec2 coin;
in vec4 surface;
out vec4 fragColor;
void main(){
    vec4 skin=texture(Sampler0,coin);
    if(skin.a<.1)discard;
    vec3 n=normalize(normal);
    float side=pow(1.-abs(dot(n,normalize(eye))),2.);
    float luminance=dot(skin.rgb,vec3(.299,.587,.114));
    float h=-eye.y;
    float veil=.5+.5*sin(.92*h-Clock.x*1.43+sin(eye.x*.72+Clock.x*.43));
    vec3 sky=vec3(.48,.73,1.);
    vec3 dawn=vec3(1.,.72,.43);
    vec3 tint=mix(sky,dawn,.38+.3*veil);
    vec3 color=mix(vec3(.63,.79,1.)*(.09+.99*luminance),skin.rgb,.49);
    color+=tint*(.13+.39*side+.07*veil)+vec3(.20,.19,.16)*smoothstep(.79,1.,luminance);
    float opacity=surface.a*(.82+.16*veil)*skin.a;
    // Both the face and its outer skin layer occupy the top quarter of a player skin.
    // Let the face resolve before the bright crown opens behind it.
    if(coin.y < .25){
        float face=smoothstep(.0,.49,surface.a);
        opacity=face*skin.a;
        color=mix(color,tint,.08+.11*side);
    }
    fragColor=vec4(color,opacity);
}
