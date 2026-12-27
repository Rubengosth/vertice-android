package dev.vertice.assistant;

/** Short volatile audio pre-roll, emptied after wake or mute; never written to storage. */
final class WakeBuffer {
    private final short[] samples;private int cursor,size;
    WakeBuffer(int capacity){samples=new short[capacity];}
    void add(short[] source,int count){for(int i=0;i<count;i++){samples[cursor]=source[i];cursor=(cursor+1)%samples.length;if(size<samples.length)size++;}}
    short[] snapshot(){short[] out=new short[size];int start=(cursor-size+samples.length)%samples.length;for(int i=0;i<size;i++)out[i]=samples[(start+i)%samples.length];return out;}
    void clear(){java.util.Arrays.fill(samples,(short)0);cursor=0;size=0;}
}
