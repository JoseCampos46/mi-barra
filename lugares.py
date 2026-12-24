import duckdb,json,re,urllib.request
from collections import Counter
c=duckdb.connect();c.execute("INSTALL httpfs;LOAD httpfs;INSTALL spatial;LOAD spatial;SET s3_region='us-west-2'")
x=urllib.request.urlopen('https://overturemaps-us-west-2.s3.amazonaws.com/?list-type=2&prefix=release/&delimiter=/',timeout=60).read().decode()
R=sorted(re.findall(r'<Prefix>release/([^<]+)/</Prefix>',x));print('versiones',R)
B={'cali':(-76.60,3.31,-76.44,3.53),'candelaria':(-76.49,3.33,-76.27,3.48),'medellin':(-75.66,6.14,-75.50,6.35)}
for r in reversed(R):
    try:
        print(c.execute(f"DESCRIBE SELECT * FROM read_parquet('s3://overturemaps-us-west-2/release/{r}/theme=places/type=place/*',hive_partitioning=1)").fetchall());break
    except Exception as e: print(r,str(e)[:300])
P=f"s3://overturemaps-us-west-2/release/{r}/theme=places/type=place/*"
for n,(a,b,d,e) in B.items():
    q=c.execute(f"SELECT ST_X(geometry),ST_Y(geometry),names.primary,basic_category,confidence FROM read_parquet('{P}',hive_partitioning=1) WHERE bbox.xmin BETWEEN {a} AND {d} AND bbox.ymin BETWEEN {b} AND {e}").fetchall()
    json.dump([[round(z[0],6),round(z[1],6),z[2],z[3],round(z[4] or 0,2)] for z in q if z[2]],open(f'ov_{n}.json','w'),ensure_ascii=False,separators=(',',':'))
    print(n,len(q),Counter(round(z[4] or 0,1) for z in q).most_common());print(Counter(z[3] for z in q).most_common(150))
P=P.replace('theme=places/type=place','theme=buildings/type=building')
for n,(a,b,d,e) in B.items():
    try: print('casas',n,c.execute(f"SELECT count(*),count(height),count(num_floors),avg(ST_NPoints(geometry)) FROM read_parquet('{P}',hive_partitioning=1) WHERE bbox.xmin BETWEEN {a} AND {d} AND bbox.ymin BETWEEN {b} AND {e}").fetchall(),flush=True)
    except Exception as x: print(x)
