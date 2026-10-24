package com.algorithmstudio;

import com.algorithmstudio.service.input.*;
import java.nio.file.*;
import java.util.*;

public final class InputHardeningValidationRunner {
    private static int checks;
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory(Path.of("target"), "input-check-");
        try {
            Path utf8 = dir.resolve("source.json"); Files.writeString(utf8, "{\"name\":\"Tiến trình\"}");
            require(InputSupport.readFile(utf8).contains("Tiến trình"), "UTF8 file input");
            Path big = dir.resolve("large.txt"); Files.write(big, new byte[InputSupport.MAX_BYTES+1]);
            boolean denied=false; try { InputSupport.readFile(big); } catch(java.io.IOException ex) { denied=true; } require(denied,"File bound");
            Path malformed = dir.resolve("invalid.txt"); Files.write(malformed,new byte[]{(byte)0xC3,0x28});
            denied=false; try { InputSupport.readFile(malformed); } catch(java.io.IOException ex) { denied=true; } require(denied,"Malformed UTF8 rejected");
            for (String raw : List.of("{x:1}","{'x':1}","{\"x\":NaN}","{\"x\":1,}","{} {}","/*comment*/{}","[".repeat(65)+"]".repeat(65))) {
                boolean fail=false; try { InputSupport.parseJson(raw); } catch(IllegalArgumentException ex) { fail=true; } require(fail,"Strict bounded JSON " + raw.substring(0,Math.min(20,raw.length())));
            }
            require(InputSupport.integer("-2147483648","priority")==Integer.MIN_VALUE,"Signed priority lower bound");
            require(InputSupport.integer("2147483647","priority")==Integer.MAX_VALUE,"Signed priority upper bound");
            require(InputSupport.csvField("P,\"1").equals("\"P,\"\"1\""),"CSV export escaping");
            require(InputSupport.csvField("P1").equals("P1"),"Default CSV names unchanged");
            boolean schema=false; try { new CpuInputParser().parse("[{\"name\":\"P1\",\"arrival\":0}]","JSON","RR","3","Lower number = higher priority"); } catch(InputValidationException ex) { schema=true; } require(schema,"Schema classified as validation");
            require(new CpuInputParser().parse("[]","JSON","FCFS","7","Lower number = higher priority").getQuantum()==7,"NonRR parameter preserved");
            System.out.println("INPUT_HARDENING_PASS checks="+checks);
        } finally {
            for(Path file : List.of(dir.resolve("source.json"),dir.resolve("large.txt"),dir.resolve("invalid.txt"))) Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
    private static void require(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
}
