#version 150
#moj_import <fog.glsl>
#moj_import <light.glsl>
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat3 IViewRotMat;
uniform int FogShape;
uniform mat4 Joints[148];
uniform vec4 Params;
uniform vec3 Expression;
uniform sampler2D FaceOffsets;
uniform float FaceWeights[22];
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
out float vertexDistance;
out vec4 tint;
out vec2 uv;
vec3 surface;
vec3 rotateQ(vec4 q,vec3 v){
    return v+2.*cross(q.xyz,cross(q.xyz,v)+q.w*v);
}
void main(){
    ivec4 j=ivec4(UV1.x,UV1.x>>8,UV1.y,UV1.y>>8)&255;
    vec4 w=Color/max(dot(Color,vec4(1.0)),0.001);
    vec3 pos=Position;
    vec3 p;
    vec3 c=vec3(ivec3(UV2.y,UV2.x>>8,UV2.x)&255)/255.;
    if(Params.x==9.){
        p=(Joints[0]*vec4(pos,1.)).xyz;
        surface=normalize(mat3(Joints[0])*Normal);
    }else if(Params.x>=3.){
        if(Params.x==3. || Params.x==4.){
            if(Expression.z<0.){
                vec3 offsets=vec3(0.);
                for(int i=0;i<22;i++){
                    if(abs(FaceWeights[i])<.00001)continue;
                    int at=UV2.x*22+i;
                    vec3 xyz=texelFetch(FaceOffsets,ivec2(at&255,at>>8),0).rgb;
                    offsets+=(xyz*255.-128.)*FaceWeights[i];
                }
                pos+=offsets/3200.;
            }else{
                vec3 delta=c*255.-128.;
                pos+=(delta*(pos.y>2.14?Expression.x:Expression.y)+(vec3(j.yzw)-128.)*Expression.z)/3200.;
            }
            c=vec3(1.);
        }
        // Joints[0] is the unmodified camera transform. Remaining columns store
        // rigid transforms as real and dual quaternions in model space.
        vec4 ref=Joints[j.x+1][0];
        vec4 q=ref*w.x,d=Joints[j.x+1][1]*w.x;
        for(int i=1;i<4;i++){
            if(w[i]<=0.)break;
            int b=j[i]+1;
            float k=dot(ref,Joints[b][0])<0.?-w[i]:w[i];
            q+=Joints[b][0]*k;d+=Joints[b][1]*k;
        }
        float inv=inversesqrt(max(dot(q,q),.000001));
        q*=inv;d*=inv;
        vec3 tr=2.*(q.w*d.xyz-d.w*q.xyz+cross(q.xyz,d.xyz));
        p=(Joints[0]*vec4(rotateQ(q,pos)+tr,1.)).xyz;
        surface=normalize(mat3(Joints[0])*rotateQ(q,Normal));
    }else{
        mat4 skin=Joints[j.x]*w.x+Joints[j.y]*w.y;
        if(w.z>0.)skin+=Joints[j.z]*w.z;
        if(w.w>0.)skin+=Joints[j.w]*w.w;
        p=(skin*vec4(pos,1.0)).xyz;
        surface=normalize(mat3(skin)*Normal);
    }
    gl_Position=ProjMat*ModelViewMat*vec4(p,1.0);
    vertexDistance=fog_distance(ModelViewMat,IViewRotMat*p,FogShape);
    uv=UV0;
    if(Params.x==1.0){
        float rim=1.-abs(surface.z);
        float glint=max(0.,dot(surface,vec3(-.56,.64,.51)));
        if(c.r>c.g*3. && c.r>.137)c+=Params.y*vec3(.45,.05,0.);
        else if(c.r<.49)c+=vec3(.67,.81,1.16)*(.067*rim*rim+.094*pow(glint,4.));
    }
    if(Params.x>=3.){
        // Neutral studio key and fill. Neither the dimension lightmap nor
        // world time changes the character's albedo or casts a color tint.
        float key=smoothstep(-.65,.88,dot(surface,normalize(vec3(-.38,.72,.61))));
        // For the soul and lance Params.zw carry fill and key intensity.
        float shade=mix(Params.z,Params.w,key);
        if(Params.x==8.)c.r*=1.08;
        tint=vec4(c*shade,1.);
    }else{
        vec4 light=texelFetch(Sampler2,ivec2(Params.zw),0);
        tint=minecraft_mix_light(Light0_Direction,Light1_Direction,surface,vec4(min(c,vec3(1.)),1.))*light;
        if(Params.x==2.)tint=vec4(c,1.);
    }
}
