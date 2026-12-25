import re,sys
s=open('u.xml',encoding='utf8').read(); m=re.search(r'content-desc="H\|([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]',s)
e,ox,oy=map(float,m[1].split('|')); x,y=float(sys.argv[1]),float(sys.argv[2]); print(round(int(m[2])+x*e+ox),round(int(m[3])+oy-y*e))
