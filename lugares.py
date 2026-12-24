import json,sys,glob
from collections import Counter
for c in('cali','candelaria','medellin'):
    d=json.load(open(f'/tmp/ov_{c}.geojson'));F=d['features'];print(c,'lugares Overture',len(F))
    print(json.dumps(F[0],ensure_ascii=False)[:1500])
    cc=Counter();cf=Counter();ds=Counter()
    for f in F:
        p=f['properties'];k=(p.get('categories') or {}).get('primary');cc[k]+=1;cf[round((p.get('confidence') or 0),1)]+=1
        for s in p.get('sources') or []:ds[s.get('dataset')]+=1
    print(cf.most_common(),ds.most_common());print(cc.most_common(120))
    if c=='candelaria':
        for f in F:
            x,y=f['geometry']['coordinates']
            if abs(x+76.4584)<.006 and abs(y-3.4096)<.006: print(round(x,5),round(y,5),(f['properties'].get('names') or {}).get('primary'),(f['properties'].get('categories') or {}).get('primary'),round(f['properties'].get('confidence') or 0,2))
