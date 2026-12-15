from pathlib import Path
import struct,zlib,io
def num(f,fmt):
 return struct.unpack('>'+fmt,f.read(struct.calcsize('>'+fmt)))[0]
def string(f):return f.read(num(f,'H')).decode('utf8','replace')
def tag(f,t):
 if t<=6:return num(f,'_bhiqfd'[t])
 if t==8:return string(f)
 if t==9:
  k=num(f,'B')
  return [tag(f,k) for _ in range(num(f,'i'))]
 if t==10:
  d={}
  while k:=num(f,'B'):
   key=string(f);d[key]=tag(f,k)
  return d
 return f.read(num(f,'i')*{7:1,11:4,12:8}[t])
def chunks(path):
 _,rx,rz,_=path.name.split('.')
 data=path.read_bytes()
 for i in range(1024):
  off=int.from_bytes(data[i*4:i*4+3],'big')*4096
  if not off:continue
  n=int.from_bytes(data[off:off+4],'big')
  f=io.BytesIO(zlib.decompress(data[off+5:off+4+n]))
  assert num(f,'B')==10
  string(f)
  yield (int(rx)*32+i%32)*16,(int(rz)*32+i//32)*16,tag(f,10)
def convert(file):
 with open(file.with_suffix('.bin'),'wb') as out:
  for x,z,c in chunks(file):
   for sec in c.get('sections',[]):
    s=sec.get('block_states')
    if not s:continue
    pal=[int(k['Name'].split(':')[-1] not in ('air','cave_air','void_air','short_grass','tall_grass','light','torch')) for k in s['palette']]
    if not any(pal):continue
    out.write(struct.pack('>iii',x,sec['Y']*16,z))
    if len(pal)==1:out.write(bytes([1])*4096);continue
    b=max(4,(len(pal)-1).bit_length());mask=(1<<b)-1
    out.write(bytes(pal[(val>>j)&mask] for val, in struct.iter_unpack('>Q',s['data']) for j in range(0,65-b,b))[:4096])
if __name__=="__main__":
 for name in ['r.-2.-1','r.-2.-2']:convert(Path('terrain/'+name+'.mca'))
