import re
TAGS=('activity-alias','activity','service','receiver','provider')
def partir(s):
    """Devuelve (cabeza, [bloques], pie). cabeza incluye <application ...>, pie incluye </application>..."""
    i=s.index('<application'); j=s.index('>',i)+1
    k=s.index('</application>')
    body=s[j:k]
    body=re.sub(r'<!--.*?-->','',body,flags=re.S)
    bloques=[];p=0;otros=[]
    while True:
        m=re.search(r'<(activity-alias|activity|service|receiver|provider)\b',body[p:])
        if not m: otros.append(body[p:]);break
        st=p+m.start(); otros.append(body[p:st])
        tag=m.group(1)
        # fin de la etiqueta de inicio (respetando comillas)
        q=st;inq=False
        while True:
            ch=body[q]
            if ch=='"': inq=not inq
            if ch=='>' and not inq: break
            q+=1
        if body[q-1]=='/': fin=q+1
        else:
            fin=body.index('</%s>'%tag,q)+len('</%s>'%tag)
        bloques.append(body[st:fin]); p=fin
    resto=''.join(otros).strip()
    return s[:j], bloques, s[k:], resto
def nombre(b):
    return re.search(r'android:name="([^"]+)"',b).group(1)
