"""Âm thanh Vòng mật mã, tạo hoàn toàn bằng toán. Chạy trong tools: python sounds.py"""
import numpy as np, wave, subprocess, os, imageio_ffmpeg
SR=44100; rng=np.random.default_rng(21); OUT='../app/src/main/res/raw/'
def T(s): return np.arange(int(SR*s))/SR
def filt(x,a,b):
    X=np.fft.rfft(x); f=np.fft.rfftfreq(len(x),1/SR)+1; return np.fft.irfft(X/(1+(a/f)**4)/(1+(f/b)**4),len(x))
def verb(x,sec,mix,wrap=False):
    n=int(SR*sec); m=x.shape[1] if wrap else x.shape[1]+n; out=[]
    for c in range(2):
        ir=filt(rng.standard_normal(n)*np.exp(-np.arange(n)/SR*6/sec),200,6000); ir/=np.sqrt((ir**2).sum())
        L=m if wrap else 2**int(np.ceil(np.log2(m))); d=np.zeros(m); d[:x.shape[1]]=x[c]; out.append(d*(1-mix)+np.fft.irfft(np.fft.rfft(x[c],L)*np.fft.rfft(ir,L),L)[:m]*mix)
    return np.stack(out)
def save(n,x,peak):
    if x.ndim==1: x=np.stack([x,x])
    x=x/np.abs(x).max()*peak; w=wave.open(n+'.wav','wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR); w.writeframes((x.T*32767).astype('<i2').tobytes()); w.close()
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-y','-loglevel','error','-i',n+'.wav','-c:a','libvorbis','-q:a','4',OUT+n+'.ogg'],check=True); os.remove(n+'.wav')
def put(x,at,b,p=.5):
    ix=(at+np.arange(len(b)))%x.shape[1]; x[0,ix]+=b*(1-p)*1.4; x[1,ix]+=b*p*1.4
def glass(f,s,d,br=1.):
    t=T(s); return sum(a*np.sin(2*np.pi*f*r*t+i)*np.exp(-t*d*(1+i*.8)) for i,(r,a) in enumerate([(1,1),(2.71,.45*br),(5.15,.28*br),(8.4,.14*br)]))*np.clip(t/.0008,0,1)
c=glass(2900,.12,60); c[:120]+=rng.standard_normal(120)*np.linspace(.7,0,120); d=np.roll(glass(3600,.12,70),700)*.5; d[:700]=0
save('clack',verb(np.stack([c+d,c+.7*d]),.25,.15),.6)
c=glass(4300,.05,120)*.6; c[:60]+=rng.standard_normal(60)*np.linspace(.8,0,60); save('tick',c,.4)
c=glass(1046.5,1.1,6,.5); save('note',verb(np.stack([c,c]),.9,.25),.6)
t=T(.10); save('pop',np.sin(2*np.pi*(420*t+2600*t*t))*np.exp(-t*38)*np.clip(t/.002,0,1),.45)
t=T(.28); save('wrong',(np.sin(2*np.pi*190*t)+.4*np.sin(2*np.pi*285*t))*np.exp(-t*12)*np.clip(t/.004,0,1)*(1-.5*(np.sin(2*np.pi*17*t)>0)),.45)
x=np.zeros((2,int(SR*1.6)))
for i,f in enumerate([784,988,1175,1568,1976,2349]): put(x,int(SR*.055*i),glass(f,1.2,5,.6)*.6,.25+.1*i)
save('win',verb(x,1.6,.35),.8)
x=np.zeros((2,int(SR*.9)))
for i in range(16): put(x,int(SR*(.02*i+rng.random()*.02)),glass(rng.choice([2093,2637,3136,3520,4186]),.5,14,.4)*.4*(1-i/20),rng.random())
save('spark',verb(x,.9,.35),.5)
# Nhạc nền: kalimba thưa, 32 giây lặp liền
D=32; x=np.zeros((2,SR*D)); sc=[392,440,493.9,587.3,659.3,784,880,987.8]; ch=[[196,293.7],[164.8,246.9],[130.8,196],[146.8,220]]
def kal(f,v): t=T(2.4); return v*(np.sin(2*np.pi*f*t)+.22*np.sin(2*np.pi*f*2*t)*np.exp(-t*5)+.10*np.sin(2*np.pi*f*5.8*t)*np.exp(-t*30))*np.exp(-t*2.6)*np.clip(t/.003,0,1)
for b in range(64):
    at=int(b*.5*SR)
    if b%8==0:
        for j,f in enumerate(ch[(b//8)%4]): put(x,at+j*int(.02*SR),kal(f,.5),.4+.2*j)
    if b%8==4: put(x,at,kal(ch[(b//8)%4][1],.3))
    if rng.random()<.55: put(x,at+int(rng.random()*.012*SR),kal(sc[rng.integers(0,8)],.22+.14*rng.random()),.25+.5*rng.random())
save('tune',verb(x,2.0,.3,True),.55)
