#version 150
// Animated portrait. Positions are in the uploaded artwork's 1672 x 941 coordinate space.
uniform sampler2D Sampler0;
uniform vec3 Lens;
in vec2 screen;
out vec4 fragColor;
float hash(vec2 p){
    vec3 v=fract(vec3(p.xyx)*vec3(.1031,.1030,.0973));
    v+=dot(v,v.yzx+33.33);
    return fract((v.x+v.y)*v.z);
}
float noise(vec2 p){
    vec2 i=floor(p),f=fract(p); f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+1.),f.x),f.y);
}
float mist(vec2 p){
    float v=0.,amp=.52;
    for(int j=0;j<5;j++){
        v+=noise(p)*amp;
        p=mat2(1.61,1.29,-1.29,1.61)*p+13.45;
        amp*=.50;
    }
    return v;
}
float sq(float x){return x*x;}
float flecks(vec2 p,float t,float k){
    p*=vec2(20.,13.)*k;
    p.y-=t*(2.+k); p.x-=t*1.8;
    vec2 id=floor(p);
    vec2 q=fract(p)-.5;
    float n=hash(id);
    q.x-=q.y*.32;
    return smoothstep(.91,1.,n)*exp(-sq(q.x*37.)-sq(q.y*12.))*(.52+.48*sin(t*8.+n*83.));
}
vec3 portrait(vec2 p,float side){
    vec2 uv=vec2(side<0.?p.x:1672.-p.x,p.y)/vec2(1672.,941.);
    return texture(Sampler0,clamp(uv,.001,.999)).rgb;
}
float arc(float u,float a,float b,float c,float d){
    float v=1.-u;
    return a*v*v*v+3.*b*u*v*v+3.*c*u*u*v+d*u*u*u;
}
void main(){
    float rawT=Lens.x;
    float t=max(0.,rawT);
    float pre=clamp(1.+rawT*.5,0.,1.);
    float beat=exp(-abs(pre-.38)*14.)*.55+exp(-abs(pre-.78)*16.)*.95;
    float kick=exp(-t*6.8)*step(0.,rawT);
    float advance=smoothstep(.13,1.56,t);
    vec2 frame=screen*vec2(max(836.,408.*Lens.y),-max(836./Lens.y,408.));
    frame+=(kick+.28*beat)*Lens.z*vec2(5.3*sin((t+pre)*77.),4.8*cos((t+pre)*61.));
    vec2 raw=vec2(836.,470.)+frame/(.963+.105*advance+.038*kick);
    float side=sign(raw.x-836.);
    // Eyes sit on the flanks of a broad muzzle. Project both sockets into
    // their own local coordinates before moving the lids and the pupils.
    float lateral=abs(raw.x-836.);
    float socket=(lateral-485.)/230.;
    float recede=smoothstep(.0,1.18,socket);
    float depth=1.+.22*recede;
    vec2 p=vec2(450.-socket*272.*(1.+.13*recede),
                486.+(raw.y-486.)*depth*1.12-22.*socket);
    float muzzle=smoothstep(126.,298.,lateral);
    float u=clamp((p.x-165.)/560.,0.,1.);
    float end=side<0.?597.:609.;
    float top=arc(u,359.,365.,436.,end);
    float bottom=arc(u,359.,638.,498.,end);
    float span=max(bottom-top,0.);
    float crease=top+span*(.755-.24*u);
    float delay=.009*side+.048*sq(2.*u-1.);
    float lift=smoothstep(.0,.170,t-delay)*(1.-.066*smoothstep(.21,.69,t));
    float lower=smoothstep(.024,.233,t-delay);
    float a=mix(crease,top,lift),b=mix(crease,bottom,lower);
    float gap=min(p.y-a,b-p.y);
    float gate=smoothstep(0.,.12,u)*(1.-smoothstep(.91,1.,u));
    float wake=smoothstep(-.065,.104,rawT);
    float distanceToRim=min(abs(p.y-a),abs(p.y-b));
    // Roll the two lids in opposite directions. The scales above the brow follow with less travel.
    float away=exp(-distanceToRim*.009);
    float offset=p.y<a?top-a:bottom-b;
    vec2 lid=p+vec2(-.17*offset,offset)*away;
    vec3 skin=portrait(lid,side);
    float heat=exp(-distanceToRim*.084)*gate;
    float slitEmber=exp(-abs(p.y-crease)*.088)*gate;
    float flare=1.36*kick+.13*sin(t*11.)*exp(-t);
    float preGlow=smoothstep(.02,.18,pre)*(1.-smoothstep(0.,.14,t));
    vec3 preSkin=skin*(.05+.13*pre+.24*beat);
    preSkin+=vec3(.68,.025,.018)*slitEmber*(.14+.38*pre+.72*beat);
    skin*=wake*(.36+.64*lift+.44*flare)+.001;
    skin+=vec3(.54,.018,.004)*heat*wake;
    skin=mix(skin,max(skin,preSkin),preGlow);
    // The iris stays behind the lids. Contract the slit on the convex cornea,
    // then settle the gaze toward the midline independently of the surrounding skin.
    vec2 center=vec2(side<0.?458.:442.,486.);
    vec2 q=p-center;
    float radius=clamp(dot(q/vec2(282.,165.),q/vec2(282.,165.)),0.,1.);
    float z=sqrt(1.-radius);
    float focus=smoothstep(.155,.46,t);
    q.x-=(focus*8.-6.)*z;
    q.x*=1.11;
    q.y+=(-8.+10.*focus)*z;
    q.x*=1.+(.21*focus-.48*(1.-focus))*exp(-sq(q.x/57.));
    vec2 iris=center+q;
    float swirl=mist(q*.031+vec2(.6*t,-1.23*t));
    iris+=z*vec2(swirl-.49,noise(q*.015+t)-.5)*3.3;
    vec3 fire=portrait(iris,side);
    float vein=smoothstep(.11,.85,fire.g);
    fire+=fire*vec3(.48,.81,.53)*(swirl*1.6-.6+flare+vein*.24);
    float spec=exp(-sq((q.x+54.-20.*focus)/22.)-sq((q.y+47.)/9.));
    fire+=vec3(1.,.71,.51)*spec*z;
    float opening=smoothstep(-1.2,1.2,gap)*smoothstep(.0,.05,lift)*gate;
    vec3 c=mix(skin,fire*wake,opening);
    vec2 v=frame/836.;
    float driftTime=t+pre*1.6;
    float cloud=mist(v*vec2(5.,10.)-vec2(side*.54,1.13)*driftTime);
    float halo=exp(-sq((p.x-428.)/345.)-sq((p.y-481.)/128.));
    float beam=exp(-abs(p.y-484.)*.093);
    float emberAura=max(wake,preGlow*(.22+.38*pre+.65*beat));
    c+=vec3(1.,.044,.003)*halo*emberAura*(cloud*cloud*.28+(kick+.42*beat*preGlow)*(.48+beam*.96));
    c+=vec3(1.8,.32,.065)*emberAura*(flecks(v,driftTime,1.)+flecks(v+2.,driftTime,1.9))*halo;
    c*=muzzle;
    c*=1.-smoothstep(1.27,1.50,t);
    c*=1.-smoothstep(.88,1.,abs(screen.x));
    fragColor=vec4(c,1.);
}
