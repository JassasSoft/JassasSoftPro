package com.jassas.softpro
import java.nio.ByteBuffer
import java.nio.ByteOrder
object ArscLabelPatcher {
    fun patch(arsc:ByteArray,target:String,replacement:String):Boolean{
        val b=ByteBuffer.wrap(arsc).order(ByteOrder.LITTLE_ENDIAN)
        if(arsc.size<40||b.getShort(0).toInt()!=0x0002)return false
        val poolOff=b.getShort(2).toInt()and 0xFFFF
        if(poolOff+28>arsc.size||(b.getShort(poolOff).toInt()and 0xFFFF)!=0x0001)return false
        val stringCount=b.getInt(poolOff+8);val flags=b.getInt(poolOff+16);val stringsStart=b.getInt(poolOff+20)
        val utf8=(flags and 0x100)!=0;val dataBase=poolOff+stringsStart
        if(stringCount<=0||stringCount>100_000)return false
        for(i in 0 until stringCount){
            val offPos=poolOff+28+4*i;if(offPos+4>arsc.size)return false
            val off=dataBase+b.getInt(offPos);if(off<0||off>=arsc.size)return false
            var p=off;val byteLen:Int;val lenBytes:Int
            if(utf8){val c1=b.get(p).toInt()and 0xFF;p++;if(c1 and 0x80!=0)p++
                val b1=b.get(p).toInt()and 0xFF;p++
                byteLen=if(b1 and 0x80!=0){val r=((b1 and 0x7F)shl 8)or(b.get(p).toInt()and 0xFF);p++;r}else b1;lenBytes=p-off
            }else{val c1=b.getShort(p).toInt()and 0xFFFF;p+=2
                val chars=if(c1 and 0x8000!=0){val r=((c1 and 0x7FFF)shl 16)or(b.getShort(p).toInt()and 0xFFFF);p+=2;r}else c1
                byteLen=chars*2;lenBytes=p-off}
            if(p+byteLen>arsc.size)return false
            val data=ByteArray(byteLen);System.arraycopy(arsc,p,data,0,byteLen)
            val s=String(data,if(utf8)Charsets.UTF_8 else Charsets.UTF_16LE);if(s!=target)continue
            val nb=replacement.toByteArray(if(utf8)Charsets.UTF_8 else Charsets.UTF_16LE)
            val nChars=replacement.length;val entrySize=lenBytes+byteLen+(if(utf8)1 else 2);var q=off
            if(utf8){if(replacement.any{it.isSurrogate()})return false
                if(nChars>=0x80||nb.size>=0x80)return false
                if(lenBytes+nb.size+1>entrySize)return false
                b.put(q++,nChars.toByte());b.put(q++,nb.size.toByte());nb.forEach{b.put(q++,it)};b.put(q++,0)
            }else{if(nChars>=0x8000)return false
                if(lenBytes+nb.size+2>entrySize)return false
                b.putShort(q,nChars.toShort());q+=2;nb.forEach{b.put(q++,it)};b.putShort(q,0);q+=2}
            while(q<off+entrySize)b.put(q++,0);return true}
        return false}
}
