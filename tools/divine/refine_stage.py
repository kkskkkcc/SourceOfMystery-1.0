"""Align the existing cut stone pieces after export, preserving the original UV atlas."""
import json

def refine(path):
    geo=json.loads(path.read_text(encoding="utf8"))
    def interval(cube,axis,lo,hi):
        cube['origin'][axis]=round(lo*16,5)
        cube['size'][axis]=round((hi-lo)*16,5)
    for bone in geo['minecraft:geometry'][0]['bones']:
        cubes=bone['cubes']
        if bone['name'].startswith('step_'):
            i=int(bone['name'][-1])
            top,back=(i+1)*.36,2.65-i*1.4
            front=back+1.4
            # Adjacent stone strips used to share coplanar front faces. Let the
            # brass lip alone own the outer edge, flush with the walking surface.
            interval(cubes[0],1,top-.36,top-.055)
            interval(cubes[0],2,back,front-.002)
            interval(cubes[1],1,top-.055,top)
            interval(cubes[1],2,back,front-.065)
            interval(cubes[2],1,top-.055,top)
            interval(cubes[2],2,front-.065,front)
            for sign,base in [(-1,3),(1,8 if i<4 else 7)]:
                post=cubes[base+1]
                interval(post,1,top+.1,top+.62)
                if i<4:
                    # Rails meet the centre of both narrowing balusters.
                    rail=cubes[base+4]
                    rail['rotation'][1]=round(-sign*2.454,4)
                    rail['pivot'][0]=round(sign*(2.37-i*.06)*16,5)
                    rail['origin'][0]=round(rail['pivot'][0]-.56,5)
        elif bone['name']=='landing':
            interval(cubes[1],2,-10.75,-3.015)
            interval(cubes[-1],2,-3.015,-2.95)
            interval(cubes[-1],1,1.74,1.8)
    path.write_text(json.dumps(geo,ensure_ascii=False,separators=(',',':'))+chr(10),encoding='utf8')
