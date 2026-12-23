import osmium, json, math, re
from collections import Counter
CL={'motorway':0,'trunk':1,'primary':2,'secondary':3,'tertiary':4,'residential':5,'unclassified':5,'living_street':5,'service':6,'pedestrian':7,'busway':8,'cycleway':9,'track':10}
POI={('amenity','fuel'):'Gasolina',('amenity','hospital'):'Hospital',('amenity','clinic'):'Clínica',('amenity','school'):'Colegio',('amenity','university'):'Universidad',('amenity','bank'):'Banco',('amenity','police'):'Policía',('amenity','marketplace'):'Plaza',('amenity','bus_station'):'Terminal',('amenity','place_of_worship'):'Iglesia',('shop','supermarket'):'Mercado',('shop','mall'):'Centro comercial',('leisure','stadium'):'Estadio',('amenity','fire_station'):'Bomberos'}
def armar(f,nombre,b):
    lon0=round((b[0]+b[2])/2,5);lat0=round((b[1]+b[3])/2,5);kx=math.cos(math.radians(lat0))*111320;ky=110574
    P=lambda lo,la:(round((lo-lon0)*kx*10),round((la-lat0)*ky*10))
    den=lambda p:b[0]<=p[0]<=b[2] and b[1]<=p[1]<=b[3]
    loc={};ways=[];uso=Counter();sig=[];stop=[];cross=[];lug=[];poi=[];bld=[];agua=[];parque=[];rio=[];arbol=[]
    fp=osmium.FileProcessor(f).with_locations()
    for o in fp:
        t=o.tags
        if o.is_node():
            if not len(t): continue
            p=(o.location.lon,o.location.lat)
            if not den(p): continue
            q=P(*p);h=t.get('highway')
            if h=='traffic_signals': sig+=q
            elif h=='stop': stop+=q
            elif h=='crossing': cross+=q
            if t.get('natural')=='tree': arbol+=q
            n=t.get('name')
            if n and t.get('place') in('town','village','suburb','neighbourhood','quarter','hamlet','city'): lug.append([n,t['place'],*q])
            if n:
                for k,v in POI.items():
                    if t.get(k[0])==k[1]: poi.append([n,v,*q]);break
        elif o.is_way():
            try: g=[(n.ref,n.location.lon,n.location.lat) for n in o.nodes if n.location.valid()]
            except Exception: continue
            if len(g)<2 or not any(den(x[1:]) for x in g): continue
            h=t.get('highway','');link=h.endswith('_link');h=h.replace('_link','')
            if h in CL and t.get('area')!='yes' and t.get('service') not in('parking_aisle','driveway','drive-through') and t.get('access')!='no':
                c=CL[h];ow=t.get('oneway','');jn=t.get('junction') in('roundabout','circular')
                d=1 if ow in('yes','1','true') or jn or (h=='motorway' and ow!='no') else (2 if ow=='-1' else 0)
                m=re.match(r'\d+',t.get('lanes','') or '');ln=min(8,int(m.group())) if m else 0
                br=1 if t.get('bridge') not in(None,'no') else (2 if t.get('tunnel') not in(None,'no') else 0)
                nm=t.get('name') or t.get('ref') or ''
                if d==2: g=g[::-1];d=1
                ways.append((c,d,ln,1 if link else 0,1 if jn else 0,br,nm,g))
                for x in g: uso[x[0]]+=1
                uso[g[0][0]]+=1;uso[g[-1][0]]+=1
            elif t.get('building') and g[0][0]==g[-1][0]:
                l=t.get('building:levels','');m=re.match(r'\d+',l or '');bld.append((int(m.group()) if m else 0,[P(*x[1:]) for x in g[:-1]]))
            elif g[0][0]==g[-1][0] and (t.get('natural')=='water' or t.get('waterway')=='riverbank'): agua.append([P(*x[1:]) for x in g[:-1]])
            elif g[0][0]==g[-1][0] and (t.get('leisure') in('park','pitch','garden','golf_course') or t.get('landuse') in('grass','forest','recreation_ground') or t.get('natural')=='wood'): parque.append([P(*x[1:]) for x in g[:-1]])
            elif t.get('waterway') in('river','stream','canal'): rio.append((8 if t['waterway']=='river' else 3,[P(*x[1:]) for x in g]))
            n=t.get('name')
            if n:
                for k,v in POI.items():
                    if t.get(k[0])==k[1]:
                        cx=sum(x[1] for x in g)/len(g);cy=sum(x[2] for x in g)/len(g);poi.append([n,v,*P(cx,cy)]);break
    nid={};nodos=[];nombres={'':0};E=[]
    def N(r):
        if r[0] not in nid:
            nid[r[0]]=len(nid);nodos.extend(P(*r[1:]))
        return nid[r[0]]
    def simp(pts,tol):
        if len(pts)<3:return pts
        (x0,y0),(x1,y1)=pts[0],pts[-1];dx,dy=x1-x0,y1-y0;L=math.hypot(dx,dy);best=0;bi=0
        for i in range(1,len(pts)-1):
            d=abs((pts[i][0]-x0)*dy-(pts[i][1]-y0)*dx)/L if L else math.hypot(pts[i][0]-x0,pts[i][1]-y0)
            if d>best:best,bi=d,i
        if best<=tol:return [pts[0],pts[-1]]
        return simp(pts[:bi+1],tol)[:-1]+simp(pts[bi:],tol)
    ne=0
    for c,d,ln,lk,jn,br,nm,g in ways:
        if nm not in nombres:nombres[nm]=len(nombres)
        s=0
        for i in range(1,len(g)):
            if uso[g[i][0]]>1 or i==len(g)-1:
                tr=g[s:i+1];s=i
                a,z=N(tr[0]),N(tr[-1]);pts=simp([P(*x[1:]) for x in tr],2.5)
                E+=[a,z,c,d|lk<<1|jn<<2|br<<3,ln,nombres[nm],len(pts)-2]
                p=pts[0]
                for q in pts[1:-1]:E+=[q[0]-p[0],q[1]-p[1]];p=q
                ne+=1
    def pol(L,ex=None,tol=6):
        o=[]
        for k in L:
            e,pts=(k if ex else (None,k));pts=simp(pts+[pts[0]],tol)[:-1] if len(pts)>4 else pts
            if len(pts)<3:continue
            if ex:o.append(e)
            o.append(len(pts));p=(0,0)
            for q in pts:o+=[q[0]-p[0],q[1]-p[1]];p=q
        return o
    R=[]
    for w,pts in rio:
        pts=simp(pts,10);R+=[w,len(pts)];p=(0,0)
        for q in pts:R+=[q[0]-p[0],q[1]-p[1]];p=q
    J=dict(nombre=nombre,lat0=lat0,lon0=lon0,kx=kx,ky=ky,b=b,nombres=list(nombres),nodos=nodos,vias=E,sem=sig,pare=stop,cebra=cross,lugares=lug,sitios=poi,casas=pol(bld,True),agua=pol(agua),verde=pol(parque),rios=R,arboles=arbol)
    json.dump(J,open(f.split('/')[-1].replace('.pbf','.json'),'w'),ensure_ascii=False,separators=(',',':'))
    print(nombre,'tramos',ne,'nodos',len(nid),'puntos',len(E),'nombres',len(nombres),'semaforos',len(sig)//2,'pare',len(stop)//2,'cebra',len(cross)//2,'lugares',len(lug),'sitios',len(poi),'casas',len(bld),'pisos',sum(1 for x in bld if x[0]),'agua',len(agua),'verde',len(parque),'arboles',len(arbol)//2)
    print('  carriles puestos',sum(1 for w in ways if w[2]),'de',len(ways),'un sentido',sum(1 for w in ways if w[1]),Counter(w[0] for w in ways).most_common())
    for k in J: print('  ',k,len(json.dumps(J[k])),end='')
    print()
armar('/tmp/cali.pbf','Cali',(-76.60,3.31,-76.44,3.53))
armar('/tmp/candelaria.pbf','Candelaria',(-76.49,3.33,-76.27,3.48))
armar('/tmp/medellin.pbf','Medellín',(-75.66,6.14,-75.50,6.35))
