#version 150
uniform sampler2D Sampler0;
uniform vec2 Origin;
uniform vec4 Pulse;
in vec2 screen;
out vec4 fragColor;

void main(){
    vec2 uv=screen*.5+.5;
    vec2 ratio=vec2(Pulse.x,1.);
    vec2 p=(uv-Origin)*ratio;
    float r=max(length(p),.0001);
    vec2 n=p/r;
    vec2 ortho=vec2(-n.y,n.x);
    float t=Pulse.y, strength=Pulse.z, impact=Pulse.w;
    float mask=smoothstep(.064,.31,r);
    float phase=dot(n,vec2(4.2,-7.9))+.41*sin(12.*n.x+7.*t);
    float travel=r-t*mix(2.62,4.63,impact);
    float wake=1.-smoothstep(.0,.23,travel);
    float front=exp(-travel*travel*92.);
    float air=sin(27.*r-35.*t+phase*.52)+.53*sin(52.*r-59.*t+phase);
    float throb=.5+.5*sin(26.*t+.64*sin(11.*t));
    float surge=exp(-t*5.6);
    // Successive compression and rarefaction carry geometry away from the muzzle.
    // Keep the face sharp while the pillars and horizon flex around it.
    float amount=strength*mask*(.32+.68*wake);
    float offset=(.031+.019*impact)*front+.008*air+.006*throb+.025*surge;
    vec2 drift=(n*offset+ortho*.0034*sin(phase*2.+t*32.+r*19.))*amount;
    vec2 center=uv-drift/ratio;
    vec2 spread=n/ratio*amount*(.007+.014*throb+.025*front+.038*surge+.021*impact);
    vec2 split=n/ratio*(.0022+.003*front)*amount;
    // Bounded radial shutter and subtle colour separation. No drawn white rings.
    vec3 rgb=texture(Sampler0,center).rgb*.28;
    rgb+=texture(Sampler0,center-spread*.24).rgb*.22;
    rgb+=texture(Sampler0,center-spread*.51).rgb*.18;
    rgb+=texture(Sampler0,center-spread*.76).rgb*.13;
    rgb+=texture(Sampler0,center-spread).rgb*.09;
    rgb+=texture(Sampler0,center+spread*.18).rgb*.10;
    rgb.r=mix(rgb.r,texture(Sampler0,center+split).r,.46*amount);
    rgb.b=mix(rgb.b,texture(Sampler0,center-split).b,.46*amount);
    float edge=smoothstep(.12,1.15,dot(screen,screen));
    rgb*=1.-strength*edge*(.31+.12*throb);
    rgb+=vec3(.097,.079,.12)*amount*(front+.66*surge+.14*throb);
    fragColor=vec4(rgb,1.);
}
