package com.sourceofmystery.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Blend unit dual quaternions in a common hemisphere to keep the volume of bending limbs. */
final class SoulDeformation {
    private final Quaternionf q=new Quaternionf();
    private final Matrix4f[] data;
    private final Matrix4f local=new Matrix4f(),view=new Matrix4f();
    SoulDeformation(int count){
        data=new Matrix4f[count];
        for(int i=0;i<count;i++)data[i]=new Matrix4f();
    }
    void prepare(Matrix4f[] bones){
        for(int i=0;i<data.length;i++){
            var m=bones[i];m.getNormalizedRotation(q).normalize();
            float a=m.m30()/32,b=m.m31()/32,c=m.m32()/32;
            data[i].set(q.x,q.y,q.z,q.w,
                    a*q.w+b*q.z-c*q.y,b*q.w+c*q.x-a*q.z,c*q.w+a*q.y-b*q.x,-a*q.x-b*q.y-c*q.z,
                    0,0,0,0,0,0,0,0);
        }
    }
    void upload(Matrix4f root){
        DragonSkin.start();DragonSkin.joint(root);
        for(var m:data)DragonSkin.joint(m);
        DragonSkin.finish();
    }
    Matrix4f blend(int[] ids,float[] weights,int start,Matrix4f root){
        Matrix4f ref=data[ids[start]];
        float x=0,y=0,z=0,w=0,a=0,b=0,c=0,d=0;
        for(int i=start;i<start+4&&weights[i]>0;i++){
            var m=data[ids[i]];float t=weights[i];
            if(m.m00()*ref.m00()+m.m01()*ref.m01()+m.m02()*ref.m02()+m.m03()*ref.m03()<0)t=-t;
            x+=t*m.m00();y+=t*m.m01();z+=t*m.m02();w+=t*m.m03();
            a+=t*m.m10();b+=t*m.m11();c+=t*m.m12();d+=t*m.m13();
        }
        float s=2/(x*x+y*y+z*z+w*w);
        local.rotation(q.set(x,y,z,w).normalize()).setTranslation(s*(w*a-x*d+y*c-z*b),
                s*(w*b-y*d+z*a-x*c),s*(w*c-z*d+x*b-y*a));
        return root.mul(local,view);
    }
}