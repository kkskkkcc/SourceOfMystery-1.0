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
    // Spherical distance keeps the silver lining locked to the silhouette.
    float r=length(ray-Center);
    vec2 p=ray.xz/(1.32+max(-.8,ray.y));
    vec2 drift=vec2(t*.19,-t*.071);
    float base=vapor(p*6.+drift);
    float ridges=vapor(p*17.+vec2(base*3.3,-base*1.8)-drift*.74);
    float billow=mix(base,ridges,.50);
    float light=exp(-r*r*2.55);
    float rim=smoothstep(.29,.88,billow);
    float edge=pow(max(0.,1.-abs(billow-.54)*6.8),3.);
    vec3 color=vec3(.028,.016,.051)+vec3(.096,.036,.125)*rim;
    color+=light*(.39+charge*.69)*mix(vec3(.18,.027,.045),vec3(.35,.27,.51),charge)
           *(.24+1.37*rim+.32*edge);
    color+=vec3(.19,.016,.04)*(1.-charge)*pow(max(0.,base*1.1),3.);
    // Sheet lightning lights the cloud volume from inside.
    color+=flash*vec3(.60,.54,.77)*(.12+.88*light)*(.16+.95*rim+.44*edge);
    color+=light*light*vec3(.081,.044,.103);
    fragColor=vec4(color,Storm.y*smoothstep(-.43,.08,ray.y));
}
