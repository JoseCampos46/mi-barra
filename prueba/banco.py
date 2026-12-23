import onnxruntime as ort,numpy as np,time,resource,sys,os
f=sys.argv[1]; h=int(sys.argv[2])
import threading
def rss(): return int(open('/proc/self/statm').read().split()[1])*4/1024
so=ort.SessionOptions(); so.intra_op_num_threads=h
if len(sys.argv)>3: so.enable_cpu_mem_arena=False; so.enable_mem_pattern=False
t=time.time(); s=ort.InferenceSession(f,so,providers=['CPUExecutionProvider']); print(f,'carga',round(time.time()-t,1),'rss',round(rss()))
for i in s.get_inputs(): print(' in',i.name,i.shape,i.type)
for i in s.get_outputs(): print(' out',i.name,i.shape,i.type)
d={i.name:np.random.randn(*i.shape).astype('f')*0.1 for i in s.get_inputs()}
for k in range(2):
    t=time.time(); r=s.run(None,d); print(' corre',round(time.time()-t,2),'s')
print(' pico MB',resource.getrusage(resource.RUSAGE_SELF).ru_maxrss/1024)
