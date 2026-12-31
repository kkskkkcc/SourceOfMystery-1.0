#version 150
in vec2 plane;
uniform float Age;
out vec4 fragColor;

float hash(vec2 p){
    vec3 q=fract(p.xyx*vec3(.1031,.1030,.0973));
    q+=dot(q,q.yzx+33.33);
    return fract((q.x+q.y)*q.z);
}
float gas(vec2 p){
    vec2 i=floor(p),u=fract(p);
    u=u*u*(3.-2.*u);
    return mix(mix(hash(i),hash(i+vec2(1,0)),u.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1)),u.x),u.y);
}
float ridge(float x,float scale){return 1./(1.+x*x*scale*scale);}
vec2 turn(vec2 v,float a){float s=sin(a),c=cos(a);return mat2(c,s,-s,c)*v;}

void main(){
    float r=max(length(plane),.0001);
    if(r>3.78)discard;
    if(Age>=116.){
        float age=Age-116.;
        float travel=1.-exp(-age*.149);
        vec2 dir=plane/r;
        float pressure=gas(dir*7.4+age*.09)*.65+gas(dir*23.+r*2.)*.35;
        float d=r-travel*(2.48+.87*pressure);
        float mist=gas(dir*13.2+vec2(d,age*.15))*gas(plane*9.-dir*age*.19);
        float shell=ridge(d,6.+mist*5.)*.67+ridge(d+.07,2.)*mist*2.;
        float fire=ridge(r,2.8)*(1.-smoothstep(0.,5.,age))*3.;
        float opacity=(1.-smoothstep(3.,22.,age))*(1.-smoothstep(3.3,3.75,r));
        float ink=clamp(shell+fire,0.,1.);
        fragColor=vec4(vec3(.86,.92,1.)*(shell+fire),opacity*ink);
        return;
    }
    float drive=smoothstep(25.,105.,Age);
    float time=Age*(.038+.00117*Age);
    float angle=.24+.20*sin(.046*Age)+.33*drive*sin(.111*Age);
    vec2 p=turn(plane,-angle);
    vec2 dir=p/r;
    // Shear the outer mist into the faster photon orbit, without a polar UV seam.
    vec2 q=turn(dir,time-4.2*log(r));
    float coarse=gas(q*3.1+vec2(r*1.7,time*.25));
    float fine=gas(q*8.4+coarse*1.27+vec2(time*.21,r*10.));
    float dust=gas(q*21.5+vec2(17.*r+coarse,time*.8));
    float swirl=coarse*.48+fine*.34+dust*.18;
    float shadow=1.-smoothstep(.987,1.01,r);
    float light=ridge(r-1.,84.)*1.44+ridge(r-1.028,15.)*.35;
    light+=ridge(r-1.12-.033*swirl,29.)*(.2+.36*coarse);
    light+=ridge(r-1.13,3.8)*swirl*swirl*.99;
    light*=.82+.4*dir.y;
    float haze=pow(max(0.,swirl-.23),2.)*1.42*(1.-smoothstep(1.05,3.55,r));
    // The far side is bent over the shadow. The near edge crosses its lower third.
    float y=p.y+.26;
    float rear=sqrt(max(0.,1.20-.79*p.x*p.x));
    float span=abs(p.x);
    float lift=smoothstep(.35,1.54,span);
    float width=.19+.12*span;
    float h=(y-.061*p.x*p.x)/width;
    float back=(p.y-rear)/(.081+.068*span);
    vec2 strip=vec2(p.x*.84+time,h*3.2+.46*sin(p.x*2.-time));
    float plume=gas(strip)*.55+gas(strip*vec2(1.44,4.3))*.32+.13*gas(strip*6.);
    float flow=(ridge(h,7.)*.88+ridge(h-.24,10.)*.46+ridge(h+.28,9.)*.31+
                ridge(h+plume*.27,1.34)*plume*.9);
    flow*=1.14-.1*p.x;
    flow+=ridge(back,2.55)*(.22+.68*fine)*(1.-lift);
    flow*=1.-smoothstep(1.05,3.65,span);
    flow*=.60+.76*plume;
    float arm=pow(abs(q.x),10.)*ridge(r-1.47,1.08)*smoothstep(18.,44.,Age);
    float glow=(light+haze+arm*swirl*.94)*(1.-shadow)+flow;
    float dark=(1.-smoothstep(1.05,3.6,r))*(.56+.49*coarse);
    float a=clamp(max(shadow,max(dark,glow*1.76)),0.,1.)*(1.-smoothstep(3.18,3.75,r));
    vec3 silver=mix(vec3(.63,.70,.82),vec3(1.),smoothstep(.18,.95,glow));
    fragColor=vec4(silver*glow, a);
}
