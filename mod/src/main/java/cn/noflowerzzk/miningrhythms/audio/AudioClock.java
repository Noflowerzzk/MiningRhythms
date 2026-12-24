package cn.noflowerzzk.miningrhythms.audio;

import javax.sound.sampled.*;
import java.io.IOException;
import java.io.*;
import javazoom.jl.decoder.*;
import java.nio.*;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Independent PCM output: playback position comes from the audio device, never world ticks. */
public final class AudioClock implements AutoCloseable {
    private final SourceDataLine line;
    private final byte[] pcm;
    private final int rate,frameSize;
    private volatile boolean closed,paused=true;
    private volatile int written;
    private Thread writer;
    private long anchorFrame=-1,anchorNano,lastMillis;
    public AudioClock(byte[] pcm,int rate,int channels,double volume)throws LineUnavailableException{
        this.pcm=pcm;this.rate=rate;frameSize=channels*2;
        AudioFormat format=new AudioFormat(rate,16,channels,true,false);
        line=(SourceDataLine)AudioSystem.getLine(new DataLine.Info(SourceDataLine.class,format));
        line.open(format,Math.max(2048,rate*frameSize/10));
        if(line.isControlSupported(FloatControl.Type.MASTER_GAIN)){
            var gain=(FloatControl)line.getControl(FloatControl.Type.MASTER_GAIN);
            gain.setValue((float)Math.max(gain.getMinimum(),Math.min(gain.getMaximum(),20*Math.log10(Math.max(.0001,volume)))));
        }else{for(int i=0;i<pcm.length-1;i+=2){int sample=(short)((pcm[i]&255)|(pcm[i+1]<<8));short scaled=(short)(sample*volume);pcm[i]=(byte)scaled;pcm[i+1]=(byte)(scaled>>8);}}
    }
    public static AudioClock decode(byte[] ogg,double volume)throws Exception{
        Pcm pcm=decodePcm(ogg);return music(pcm,0,0,volume);
    }
    public record Pcm(byte[] bytes,int rate,int channels){}
    public static AudioClock music(Pcm pcm,int paddingMs,int duration,double volume)throws Exception{
        int frameSize=pcm.channels()*2,roll=pcm.rate()*frameSize;
        long size=Math.max((long)pcm.bytes().length+(long)paddingMs*roll/1000,(long)duration*roll/1000)+roll*2L;
        if(size>125_000_000)throw new IOException("解码音频体积超限");
        size=(size+frameSize-1)/frameSize*frameSize;
        byte[] padded=new byte[(int)size];System.arraycopy(pcm.bytes(),0,padded,roll+(int)((long)paddingMs*pcm.rate()/1000)*frameSize,pcm.bytes().length);
        return new AudioClock(padded,pcm.rate(),pcm.channels(),volume);
    }
    public static Pcm decodePcm(byte[] input)throws Exception {
        if(input.length>=4&&input[0]=='O'&&input[1]=='g'&&input[2]=='g'&&input[3]=='S')return decodeOgg(input);
        if(input.length>=12&&input[0]=='R'&&input[1]=='I'){
            try(var source=AudioSystem.getAudioInputStream(new ByteArrayInputStream(input))){
                var f=source.getFormat();if(f.getChannels()<1||f.getChannels()>2||f.getSampleRate()<8000||f.getSampleRate()>48000)throw new IOException("WAV 格式超限");
                var format=new AudioFormat(f.getSampleRate(),16,f.getChannels(),true,false);
                try(var pcm=AudioSystem.getAudioInputStream(format,source)){byte[] bytes=pcm.readNBytes(120_000_001);if(bytes.length>120_000_000)throw new IOException("WAV 解码超限");return new Pcm(bytes,(int)format.getSampleRate(),format.getChannels());}
            }
        }
        var stream=new Bitstream(new ByteArrayInputStream(input));var decoder=new Decoder();var out=new ByteArrayOutputStream();int rate=0,channels=0;
        try {Header header;while((header=stream.readFrame())!=null){var samples=(SampleBuffer)decoder.decodeFrame(header,stream);if(rate!=0&&(rate!=samples.getSampleFrequency()||channels!=samples.getChannelCount()))throw new IOException("MP3 格式中途变化");rate=samples.getSampleFrequency();channels=samples.getChannelCount();if(rate<8000||rate>48000||channels<1||channels>2)throw new IOException("MP3 格式无效");for(int i=0;i<samples.getBufferLength();i++){short s=samples.getBuffer()[i];out.write(s&255);out.write((s>>>8)&255);}stream.closeFrame();if(out.size()>120_000_000||out.size()/(double)(rate*channels*2)>611)throw new IOException("MP3 时长超限");}}finally{stream.close();}
        if(rate==0)throw new IOException("无法解码音频（支持 OGG / MP3 / PCM WAV）");return new Pcm(out.toByteArray(),rate,channels);
    }
    private static Pcm decodeOgg(byte[] ogg)throws Exception{
        ByteBuffer input=MemoryUtil.memAlloc(ogg.length).put(ogg).flip();
        try(var stack=MemoryStack.stackPush()){
            IntBuffer error=stack.mallocInt(1);long handle=STBVorbis.stb_vorbis_open_memory(input,error,null);
            if(handle==0)throw new IOException("无法解码 OGG 音频");
            int channels,rate,total;
            try(var info=STBVorbisInfo.malloc()){
                STBVorbis.stb_vorbis_get_info(handle,info);channels=info.channels();rate=info.sample_rate();total=STBVorbis.stb_vorbis_stream_length_in_samples(handle);
            }finally{STBVorbis.stb_vorbis_close(handle);}
            if(channels<1||channels>2||rate<8000||rate>48000||total<=0||total/(double)rate>611||((long)total*channels)>60_000_000)throw new IOException("音频格式或时长超限");
            IntBuffer c=stack.mallocInt(1),r=stack.mallocInt(1);ShortBuffer decoded=STBVorbis.stb_vorbis_decode_memory(input,c,r);
            if(decoded==null)throw new IOException("OGG 解码失败");
            byte[] bytes=new byte[decoded.remaining()*2];try{ByteBuffer output=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);while(decoded.hasRemaining())output.putShort(decoded.get());}finally{MemoryUtil.memFree(decoded);}
            return new Pcm(bytes,r.get(0),c.get(0));
        }finally{MemoryUtil.memFree(input);}
    }
    public static AudioClock metronome(double volume)throws Exception{
        int rate=22050;byte[] pcm=new byte[rate*30*2];
        for(int beat=2;beat<60;beat++)for(int i=0;i<rate/25;i++){
            int index=(beat*rate/2+i)*2;short s=(short)(Math.sin(i*2*Math.PI*1000/rate)*Math.exp(-i/(rate*.008))*18000);
            pcm[index]=(byte)s;pcm[index+1]=(byte)(s>>8);
        }
        return new AudioClock(pcm,rate,1,volume);
    }
    public synchronized void play(){
        if(closed)return;paused=false;line.start();anchorFrame=-1;
        if(writer==null){writer=Thread.ofPlatform().daemon().name("MiningRhythms audio").start(()->{
            try{while(!closed&&written<pcm.length){if(paused){Thread.sleep(5);continue;}int count=line.write(pcm,written,Math.min(4096,pcm.length-written));if(count>0)written+=count;} }catch(Exception ignored){}
        });}
    }
    public synchronized void pause(){if(!closed){lastMillis=millis();paused=true;line.stop();}}
    public synchronized long millis(){
        if(closed||paused)return lastMillis;
        long frames=line.getLongFramePosition(),now=System.nanoTime();
        if(frames!=anchorFrame){anchorFrame=frames;anchorNano=now;}
        double time=frames*1000.0/rate+Math.min(25,(now-anchorNano)/1_000_000.0);
        long value=(long)Math.min(time,written*1000.0/(rate*frameSize));lastMillis=Math.max(lastMillis,value);return lastMillis;
    }
    public int duration(){return (int)((long)pcm.length*1000/(rate*frameSize));}
    public boolean ended(){return millis()>=duration()-5;}
    @Override public synchronized void close(){if(closed)return;lastMillis=millis();closed=true;line.stop();line.flush();line.close();if(writer!=null)writer.interrupt();}
}
