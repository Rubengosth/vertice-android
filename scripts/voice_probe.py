import pathlib, sys, wave, struct
def convert(source,target):
    with wave.open(source,"rb") as w:
        assert w.getsampwidth()==2 and w.getnchannels()==1
        rate=w.getframerate();raw=w.readframes(w.getnframes())
    samples=struct.unpack("<"+"h"*(len(raw)//2),raw)
    out=[]
    for i in range(round(len(samples)*16000/rate)):
        index=i*rate/16000;lo=int(index);hi=min(lo+1,len(samples)-1)
        out.append(int(samples[lo]*(hi-index)+samples[hi]*(index-lo)) if hi>lo else samples[lo])
    pathlib.Path(target).write_bytes(struct.pack("<"+"h"*len(out),*out)+b"\0"*32000)
convert(sys.argv[1],sys.argv[2])
