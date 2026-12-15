from vox import *
import sys,multiprocessing,collections
def process(p):
 out=Path('water')/p.name
 if out.exists():return
 stats=collections.Counter()
 with out.with_suffix('.tmp').open('wb') as f:
  for x,z,c in chunks(p):
   if (x+753)**2+(z+238)**2>5140**2:continue
   sections={s['Y']:s['block_states'] for s in c.get('sections',[]) if 'block_states' in s}
   if not sections:stats['empty']+=1;continue
   result=[0]*256
   for y,s in sorted(sections.items(),reverse=True):
    pal=[]
    for k in s['palette']:
     name=k['Name'].split(':')[-1]
     if name in ('air','cave_air','void_air','light','structure_void'):pal.append(0)
     elif name=='water' and k.get('Properties',{}).get('level','0')=='0':pal.append(4)
     elif name in ('water','lava','powder_snow','magma_block','cactus','fire','soul_fire','campfire','soul_campfire','sweet_berry_bush','wither_rose','cobweb','pointed_dripstone','nether_portal','end_portal','end_gateway','slime_block','bubble_column','kelp','seagrass','tall_seagrass','kelp_plant') or k.get('Properties',{}).get('waterlogged')=='true':pal.append(2)
     elif name in ('short_grass','tall_grass','snow','fern','large_fern','dandelion','poppy','grass','torch','vine','dead_bush') or name.endswith(('_flower','_sapling','_tulip','_carpet')):pal.append(3)
     elif name.endswith(('_wall','_fence','_pane','_stairs','_slab','_trapdoor','_door','_gate','_sign','_rail','_rod','_lantern','_bars')):pal.append(2)
     else:pal.append(1)
    if not any(pal):continue
    bits=max(4,(len(pal)-1).bit_length());mask=(1<<bits)-1;per=64//bits
    vals=struct.unpack('>'+str(len(s.get('data',b''))//8)+'Q',s.get('data',b''))
    for i in range(256):
     if result[i]:continue
     for j in range(3840+i,i-1,-256):
      t=pal[(vals[j//per]>>(j%per*bits))&mask] if vals else pal[0]
      if t and t!=3:
       if t==4 and j>=256 and (pal[(vals[(j-256)//per]>>((j-256)%per*bits))&mask] if vals else pal[0])==4:
        result[i]=512+y*16+65+j//256;break
       result[i]=(y*16+65+j//256)*(1 if t==1 else -1);break
    if all(result):break
   stats['chunks']+=1;f.write(struct.pack('>ii256h',x,z,*result))
 out.with_suffix('.tmp').rename(out)
 print(p.name,stats,flush=True)
if __name__=='__main__':
 with multiprocessing.Pool(5) as pool:pool.map(process,list(Path(sys.argv[1]).glob('*.mca')),1)
