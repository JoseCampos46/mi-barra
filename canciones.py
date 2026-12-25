import subprocess,os
L=[("Salsa vieja","01. Grupo Niche - Cancion Uno (Video Oficial).mp3","","",1984),("Salsa vieja","Fruko y sus Tesos - Cancion Dos.mp3","","",1977),("Salsa vieja","Joe Arroyo - Cancion Tres.mp3","Joe Arroyo","Salsa",1986),
("Baladas","Camilo Sesto - Cancion Cuatro.mp3","","",1975),("Baladas","tema_sin_nombre.mp3","","",0),("Baladas","Roberto Carlos - Cancion Cinco.m4a","","",0),
("Rock","Soda Stereo - Cancion Seis.mp3","","",1990),("Rock","Queen - Cancion Siete.mp3","Queen","Rock",1981),("Rock","Queen - Cancion Siete copia.mp3","Queen","Rock",1981),("Varios","AUD-20251201-WA0003.m4a","","",0),("Varios","Banda X - Cancion Ocho.mp3","","",0)]
for i,(c,n,a,g,y) in enumerate(L):
    os.makedirs("musica/"+c,exist_ok=True)
    m=["-metadata","title=Cancion Siete"] if a=="Queen" else (["-metadata","title="+n.split(" - ")[1][:-4]] if a else [])
    if a:m+=["-metadata","artist="+a]
    if g:m+=["-metadata","genre="+g]
    if y:m+=["-metadata","date=%d"%y]
    f=[200,110,55,440,880][i%5]
    subprocess.run(["ffmpeg","-v","error","-y","-f","lavfi","-i","anoisesrc=color=%s:amplitude=0.2:duration=%d"%(["pink","brown","white"][i%3],36+(0 if a=="Queen" else i)),"-f","lavfi","-i","sine=f=%d:duration=60"%f,"-filter_complex","amix=2:duration=shortest",*m,"musica/%s/%s"%(c,n)],check=True)
