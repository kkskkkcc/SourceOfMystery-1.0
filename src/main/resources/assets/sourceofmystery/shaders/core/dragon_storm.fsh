#version 150
uniform vec3 Center;
uniform vec4 Storm;
in vec3 eyeRay;
out vec4 fragColor;

float hash(vec2 p){
    vec3 v=fract(vec3(p.xyx)*vec3(.1031,.1030,.0973));
    v+=dot(v,v.yzx+33.33);
    return fract((v.x+v.y)*v.z);
}
float noise(vec2 p){
    vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1.,0.)),f.x),
               mix(hash(i+vec2(0.,1.)),hash(i+1.),f.x),f.y);
}
float vapor(vec2 p){
    float v=0.,w=.54;
    for(int j=0;j<5;j++){
        v+=w*noise(p);p=mat2(1.58,1.28,-1.28,1.58)*p+13.77;w*=.49;
    }
    return v;
}
void main(){
    vec3 ray=normalize(eyeRay);
    float t=Storm.x,flash=Storm.z,charge=Storm.w;
    // Spherical distance keeps the silver lining locked to the silhouette, with a Rodrigues cyclonic swirl around Center.
    float r=length(ray-Center);
    float swirl=exp(-r*r*1.6)*(.35+.85*charge);
    float ang=swirl*(.95+.35*t);
    float ca=cos(ang),sa=sin(ang);
    vec3 vortexRay=ray*ca+cross(Center,ray)*sa+Center*dot(Center,ray)*(1.-ca);
    vec2 p=vortexRay.xz/(1.32+max(-.8,vortexRay.y));
    vec2 drift=vec2(t*.19,-t*.071);
    float base=vapor(p*6.+drift);
    float ridges=vapor(p*17.+vec2(base*3.3,-base*1.8)-drift*.74);
    float billow=mix(base,ridges,.50);
    float light=exp(-r*r*2.45);
    float eyeGlow=exp(-r*r*11.)*(.25+.75*charge);
    float rim=smoothstep(.29,.88,billow);
    float edge=pow(max(0.,1.-abs(billow-.54)*6.8),3.);
    vec3 color=vec3(.028,.016,.051)+vec3(.096,.036,.125)*rim;
    color+=light*(.42+.72*charge)*mix(vec3(.22,.028,.048),vec3(.38,.25,.56),charge)
           *(.24+1.37*rim+.36*edge);
    color+=eyeGlow*vec3(.36,.042,.14)*(.45+.55*rim);
    color+=vec3(.22,.018,.045)*(1.-charge*.7)*pow(max(0.,base*1.1),3.);
    // Sheet lightning lights the cloud volume from inside.
    color+=flash*vec3(.68,.54,.84)*(.14+.86*light)*(.18+.95*rim+.48*edge);
    color+=light*light*vec3(.081,.044,.103);
    fragColor=vec4(color,Storm.y*smoothstep(-.43,.08,ray.y));
}
