# un plano de mentiras, parecido a una casa: capas, colores, cotas en bloque, puertas y textos
o=[]
def g(*a):
    for k,v in zip(a[::2],a[1::2]): o.append(str(k)); o.append(str(v))
g(0,'SECTION',2,'HEADER',9,'$ACADVER',1,'AC1009',0,'ENDSEC',0,'SECTION',2,'TABLES',0,'TABLE',2,'LAYER',70,7)
for n,c in [('0',7),('MUROS',6),('PIEZAS',3),('COTAS',5),('PUERTAS',1),('TEXTOS',2),('BANO',4),('GUIAS',-8)]: g(0,'LAYER',2,n,70,0,62,c,6,'CONTINUOUS')
g(0,'ENDTAB',0,'ENDSEC',0,'SECTION',2,'BLOCKS')
def L(c,x,y,a,b): g(0,'LINE',8,c,10,x,20,y,11,a,21,b)
def T(c,x,y,h,t,r=0): g(0,'TEXT',8,c,10,x,20,y,40,h,1,t,50,r)
cot=[(0,4400,3000,4400,'3000',0),(3000,4400,6000,4400,'3000',0),(-400,0,-400,4000,'4000',1)]
for i,(x,y,a,b,t,v) in enumerate(cot):
    g(0,'BLOCK',8,'0',2,'*D%d'%i,70,1,10,0,20,0); L('COTAS',x,y,a,b)
    if v: L('COTAS',x-100,y,x+300,y); L('COTAS',x-100,b,x+300,b); T('COTAS',x-60,(y+b)/2-200,160,t,90)
    else: L('COTAS',x,y-300,x,y+100); L('COTAS',a,y-300,a,y+100); T('COTAS',(x+a)/2-200,y+60,160,t)
    g(0,'ENDBLK',8,'0')
g(0,'BLOCK',8,'0',2,'SANITARIO',70,0,10,0,20,0); g(0,'CIRCLE',8,'0',10,0,20,0,40,200); L('0',-250,200,250,200); L('0',250,200,250,450); L('0',250,450,-250,450); L('0',-250,450,-250,200); g(0,'ENDBLK',8,'0',0,'ENDSEC',0,'SECTION',2,'ENTITIES')
def P(c,pts,z=1):
    g(0,'POLYLINE',8,c,66,1,70,z)
    for x,y in pts: g(0,'VERTEX',8,c,10,x,20,y)
    g(0,'SEQEND',8,c)
P('MUROS',[(0,0),(6000,0),(6000,4000),(0,4000)]); P('MUROS',[(150,150),(5850,150),(5850,3850),(150,3850)])
L('MUROS',3000,150,3000,2400); L('MUROS',3000,3300,3000,3850); P('PIEZAS',[(3600,600),(5400,600),(5400,1400),(3600,1400)])
g(0,'ARC',8,'PUERTAS',10,3000,20,2400,40,900,50,0,51,90); L('PUERTAS',3000,2400,3900,2400)
T('TEXTOS',900,2000,220,'ALCOBA'); T('TEXTOS',3700,2900,220,'COCINA')
for i in range(3): g(0,'DIMENSION',8,'COTAS',2,'*D%d'%i,10,0,20,0,70,0)
g(0,'INSERT',8,'BANO',2,'SANITARIO',10,700,20,3200); L('GUIAS',-1000,2000,7000,2000)
g(0,'ENDSEC',0,'EOF'); open('casa.dxf','w').write('\n'.join(o)+'\n')
