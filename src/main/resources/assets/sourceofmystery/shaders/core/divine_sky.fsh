#version 150
in vec3 direction;
out vec4 fragColor;
uniform vec2 Clock;
uniform vec3 Eye;
uniform vec3 Heart;

// Continuous 3-D noise in stage space. The near, turbulent layer slides
// against a much more distant silver lining as the camera rounds the actor.
float hash(vec3 p){
    p=fract(p*vec3(.1031,.11369,.13787));
    p+=dot(p,p.yxz+19.19);
    return fract((p.x+p.y)*p.z);
}
float field(vec3 p){
    vec3 f=fract(p); f=f*f*(3.-2.*f);
    vec3 a=floor(p);
    vec2 z=mix(mix(vec2(hash(a),hash(a+vec3(0,0,1))),
                   vec2(hash(a+vec3(1,0,0)),hash(a+vec3(1,0,1))),f.x),
               mix(vec2(hash(a+vec3(0,1,0)),hash(a+vec3(0,1,1))),
                   vec2(hash(a+vec3(1,1,0)),hash(a+vec3(1,1,1))),f.x),f.y);
    return mix(z.x,z.y,f.z);
}
float mist(vec3 p){
    const mat3 bend=mat3(.00,.80,.60,-.80,.36,-.48,-.60,-.48,.64);
    float f=0., w=.53;
    for(int i=0;i<5;i++){f+=field(p)*w; p=bend*p*2.088+9.81; w*=.51;}
    return f;
}
float pulse(float time,float eventTime){
    float dt=time-eventTime;
    return smoothstep(-.076,0.,dt)*exp(-6.7*max(dt,0.))*(.68+.32*cos(47.*dt));
}
float band(float x,float w){return exp(-abs(x)/w);}
void main(){
    vec3 d=normalize(direction);
    float time=Clock.x,t=Clock.y;
    float storm=smoothstep(7.11,8.04,t)*(1.-smoothstep(9.52,9.88,t));
    float dawn=smoothstep(9.53,10.42,t);
    float finale=smoothstep(32.22,34.13,t);
    float ignite=smoothstep(9.46,9.61,t)*(1.-smoothstep(9.68,10.32,t));
    float strike=pulse(time,36.67)+pulse(time,37.91)+pulse(time,39.23);
    vec3 moon=vec3(0.,14.56,-26.5)-Eye;
    vec3 focus=mix(normalize(Heart-Eye),normalize(moon),finale);
    float a=length(d-focus);
    vec3 deep=vec3(.009,.017,.05), silver=vec3(.51,.76,1.),gold=vec3(1.,.58,.19);
    vec3 p=d*3.08+Eye*.042;
    p.y*=1.75;
    p.x+=time*.013;
    float layer=mist(p);
    float turbulent=mist(p*2.07+layer*2.3+vec3(0.,time*.029,0.));
    float cloud=smoothstep(.26,.81,layer*.63+turbulent*.45);
    float lining=pow(max(0.,1.-abs(layer+.24*turbulent-.66)),14.);
    float horizon=band(d.y+.02+.15*(cloud-.5),.24);
    vec3 col=deep*(.72+cloud);
    col+=silver*(.018+.15*cloud*cloud+.095*lining)*(.28+.72*horizon);
    col+=vec3(.16,.19,.44)*cloud*cloud*horizon*.42;
    if(storm>0.){
        float edge=band(a-.31,.24);
        vec3 stormColour=vec3(.011,.013,.042)+vec3(.23,.35,.66)*edge*(.12+.35*cloud+lining*.56);
        stormColour+=silver*strike*(.11+.86*lining)*edge;
        col=mix(col,stormColour,storm);
    }
    if(ignite>0.){
        float u=smoothstep(9.54,9.99,t);
        float front=a-(.055+.83*u);
        float warped=front+.108*(turbulent-.5);
        col+=ignite*(gold*band(warped,.10)*(.34+.49*lining)
                 +silver*band(warped,.023)*.51+vec3(.36,.56,1.)*band(a,.57)*cloud);
    }
    col+=dawn*horizon*(silver*.102+gold*.105)*(.44+cloud*1.36);
    if(finale>0.){
        // The moon has its own angular size. A turbulent limb and diffraction
        // bloom remain concentric even while the foreground camera pulls back.
        float radius=6.13/length(moon);
        float q=length(d-normalize(moon))/radius;
        float arc=atan(d.y-normalize(moon).y,d.x-normalize(moon).x);
        float rays=field(vec3(cos(arc)*46.,sin(arc)*46.,time*.108));
        float corona=band(q-1.,.49)*(.19+.38*rays*rays);
        float disk=1.-smoothstep(.987,1.005,q);
        vec3 cold=vec3(.94);
        vec3 sky=col*(1.-.76*disk)+cold*corona*(1.-.77*disk);
        sky+=cold*(.92*band(q-1.,.018)+.27*band(q-1.,.105));
        sky+=vec3(.54)*band(q-1.40,.16)*(.4+lining*.9);
        sky+=cold*pow(max(0.,1.-abs(q-1.)),4.)*.19;
        float h=d.y-.065;
        sky+=mix(vec3(.24,.39,.65),vec3(.96,.71,.41),.43)*band(h+.08*(layer-.4),.13)*(.36+cloud*.54);
        col=mix(col,sky,finale);
    }
    fragColor=vec4(col,smoothstep(4.1,5.,t)*mix(.48,1.,smoothstep(7.,8.,t)));
}
