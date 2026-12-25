import numpy as np,subprocess,os
sr=44100;rng=np.random.default_rng(1);os.makedirs('m/Musica',exist_ok=True);os.makedirs('m/Salsa vieja',exist_ok=True)
kick=np.sin(2*np.pi*60*np.arange(6000)/sr)*np.exp(-np.arange(6000)/1500);hat=np.diff(rng.normal(size=2500)*np.exp(-np.arange(2500)/500),prepend=0)
P={'c':(92,[0,1,2,3],[0,.5,.75,1,1.5,1.75,2,2.5,2.75,3,3.5,3.75],4),'m':(140,[0,1,2,3],[0,.25,.5,.75,1,1.5,2,2.5,3,3.5],4),'v':(120,[0],[1,2],3),'b':(72,[0,2],[1,3],4)}
def mk(p,gain,dur,nota):
    bpm,k,h,bar=P[p];n=sr*dur;x=np.zeros(n+4*sr);b=60/bpm;t=0
    while t<dur:
        for q in k: i=int((t+q*b)*sr); x[i:i+6000]+=kick
        for q in h: i=int((t+q*b)*sr); x[i:i+2500]+=hat*.25
        t+=bar*b
    a=np.arange(n)/sr; x=x[:n]+.25*np.sin(2*np.pi*nota*a)*(1+np.sin(2*np.pi*a/3))
    return (np.clip(x*gain,-1,1)*32767).astype('<i2').tobytes()
F=[('Musica/0001-POR QUIEN DOBLAN LAS CAMPANAS','artist','b',.9),('Musica/0002--QUEDEZAINA.----CELIA CRUZ','artist','c',.05),('Musica/0006-LA BOTELLA.SEGUNDO ROSERO','artist','b',.9),('Musica/001-CON LA PUNTA DEL PIE-D.R.A','Unknown','c',.3),
('Musica/Dario Gomes nadie es eterno','','v',.1),('Musica/01. Dario Gomez - Prueba uno (Video Oficial)','','v',.9),('Musica/Prueba dos - Darío Gómez','','v',.4),('Musica/Vicente Fernandez - Prueba tres','','v',.6),('Musica/Vicente Fernandes - Prueba cuatro','','v',.6),
('Musica/Cantor Nuevo - Prueba cinco','','c',.6),('Musica/Cantor Nuevo - Prueba seis','','c',.6),('Musica/Cantor Nuebo - Prueba siete','','c',.6),('Salsa vieja/Prueba ocho - Nadie Conocido','','m',.6),('Musica/Los Hispanos - Prueba nueve','','c',.2)]
for n,a,p,g in F:
    raw=mk(p,g,70,220+len(n)*7)
    c=['ffmpeg','-y','-loglevel','error','-f','s16le','-ar','44100','-ac','1','-i','-','-ac','2','-b:a','128k']
    if a: c+=['-metadata','artist='+a,'-metadata','title='+n.split('/')[1]]
    subprocess.run(c+['m/'+n+'.mp3'],input=raw,check=True)
subprocess.run(['ffmpeg','-y','-loglevel','error','-f','lavfi','-i','sine=300:d=32','-ac','1','-ar','16000','-b:a','8k','m/base.mp3'],check=True)
