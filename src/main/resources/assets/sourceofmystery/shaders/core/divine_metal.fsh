#version 150
uniform vec2 Clock;
in vec3 normal;
in vec3 eye;
in vec2 coin;
in vec4 surface;
out vec4 fragColor;
void main(){
    float m=floor(surface.r*255.+.5);
    vec3 v=normalize(eye);
    vec3 n=normalize(normal);
    if(dot(n,v)<0.)n=-n;
    float angle=atan(coin.y,coin.x), r=length(coin);
    float brush=sin(r*630.+.23*sin(angle*76.));
    vec3 refl=reflect(-v,n);
    float env=dot(refl,normalize(vec3(-.43,.73,.32)));
    float glint=pow(max(0.,1.-abs(env-.56)),22.)+pow(max(0.,1.-abs(env+.62)),48.);
    float sweep=pow(.5+.5*cos(3.*angle-Clock.x*1.07+r*2.),7.);
    float rim=pow(1.-max(0.,dot(n,v)),2.);
    // Obsidian, polished silver, bevels, luminous inlay and recessed enamel.
    // Keep a black midtone on the outer drum even at the peak of the moving reflection.
    float sheen=clamp(glint,0.,1.);
    float value;
    if(m==0.){
        float engraving=smoothstep(.38,.76,cos(angle*240.+abs(r-.948)*330.));
        value=.026+.067*abs(env)+.019*brush+.034*engraving+.043*sweep+.32*sheen+.15*rim;
    }else if(m==1.){
        value=.35+.24*max(0.,n.y)+.21*abs(env)+.05*brush+.11*sweep+.36*sheen+.16*rim;
    }else if(m==2.){
        value=.65+.18*abs(env)+.16*sweep+.27*sheen;
    }else if(m==3.){
        value=.88+.09*sweep+.12*sheen;
    }else{
        value=.013+.024*abs(env)+.084*sheen;
    }
    fragColor=vec4(vec3(min(1.,value)),surface.a);
}
