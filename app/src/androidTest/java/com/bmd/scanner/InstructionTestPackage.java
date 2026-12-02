package com.bmd.scanner;

import java.io.*;

/** Synthetic private package fixture; preserve the device's previous committed index. */
final class InstructionTestPackage implements AutoCloseable {
    final WorkInstructionStore store=new WorkInstructionStore(DeviceSupport.context());
    private final byte[] previous;
    InstructionTestPackage()throws Exception{
        byte[] before=null;try(InputStream in=store.index.openRead()){before=WorkInstructionStore.read(in,100000);}catch(FileNotFoundException absent){}
        previous=before;
        store.importZip(new ByteArrayInputStream(GuidedControlTest.instructionPackage(false,false,false)));
    }
    @Override public void close()throws IOException{
        if(previous==null)store.index.delete();else{FileOutputStream stream=store.index.startWrite();try{stream.write(previous);store.index.finishWrite(stream);}catch(IOException error){store.index.failWrite(stream);throw error;}}
    }
}
