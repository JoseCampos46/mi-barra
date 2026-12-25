# Piezas inventadas: DWG de mentiras con imagen por dentro (no convierten) y DWG de muestra de LibreDWG (sí convierten)
import struct,os,random,shutil,sys
from PIL import Image,ImageDraw
F=[[(0,0),(50,0),(50,36),(40,36),(40,10),(10,10),(10,36),(0,36)],[(0,0),(12,0),(12,28),(50,28),(50,40),(0,40)],[(0,0),(50,0),(50,10),(30,10),(30,40),(20,40),(20,10),(0,10)],[(0,0),(50,0),(50,40),(0,40)],[(0,0),(50,0),(50,40),(38,40),(38,12),(12,12),(12,26),(0,26)],[(0,14),(20,14),(20,0),(30,0),(30,14),(50,14),(50,24),(30,24),(30,40),(20,40),(20,24),(0,24)]]
S=bytes([0x1F,0x25,0x6D,0x07,0xD4,0x36,0x28,0x28,0x9D,0x57,0xCA,0x3F,0x9D,0x44,0x10,0x2B])
def dwg(p,i,img=True):
    im=Image.new('P',(180,112),0); d=ImageDraw.Draw(im); q=F[i%6]; d.line([(40+2*x,14+2*y) for x,y in q+[q[0]]],fill=3)
    pal=bytearray(1024); pal[12:16]=bytes([0,255,0,0]); st=180; px=b''.join(im.tobytes()[y*180:(y+1)*180] for y in range(111,-1,-1))
    bmp=struct.pack('<IiiHHIIiiII',40,180,112,1,8,0,len(px),0,0,0,0)+bytes(pal)+px
    h=b'AC1014'+bytes(7)+struct.pack('<I',88 if img else 0)+bytes(71); a=88+16+5+18
    t=S+struct.pack('<I',len(bmp)+100)+bytes([2])+struct.pack('<BII',1,a,80)+struct.pack('<BII',2,a+80,len(bmp))+bytes(80)+bmp+bytes(random.randint(500,30000))
    open(p,'wb').write(h+t if img else h+bytes(3000)); os.utime(p,(1710000000+i*4000000,)*2)
r='lib/Librería'
for c,n in (('Marquesinas',9),('Pasamanos',5),('Puertas',26),('Ventanas',40),('Ventanas/Corredizas',12),('Vitrinas',7)):
    os.makedirs(f'{r}/{c}',exist_ok=True)
    for i in range(n): dwg(f'{r}/{c}/PX-{ {"M":100,"P":200,"V":400}[c[0]]+len(c)*20+i}.dwg',i,i!=4)
for f in ('example_2000','example_r14','example_2004'): shutil.copy(f'prueba/{f}.dwg',f'{r}/Puertas/Muestra {f[-4:]}.dwg')
