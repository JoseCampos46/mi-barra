import re,sys
s=open('u.xml',encoding='utf8').read(); l=[]
for m in re.finditer(r'<node [^>]*?>',s):
    m=m[0]; t=re.search(r' text="([^"]*)"',m)[1]; d=re.search(r'content-desc="([^"]*)"',m)[1]; b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',m)[1])))
    q=sys.argv[1]
    if (q[0]=='*' and q[-1]=='*' and len(q)>2 and q[1:-1] in t) or (q[0]=='*' and (t.endswith(q[1:]) and t)) or q in (t,d) or (q.endswith('*') and (t.startswith(q[:-1]) or d.startswith(q[:-1]))): l.append(((b[0]+b[2])//2,(b[1]+b[3])//2))
i=int(sys.argv[2])
if l and i<len(l): print(*l[i])
