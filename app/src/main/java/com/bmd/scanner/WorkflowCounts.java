package com.bmd.scanner;

import java.util.*;

/** Phase identity, rather than code contents, determines replacement versus addition. */
final class WorkflowCounts {
    static final class Phase {
        final Map<String,Integer> lines; final int count,unknown;
        Phase(Map<String,Integer> lines,int count,int unknown){
            this.lines=Collections.unmodifiableMap(new LinkedHashMap<>(lines));this.count=count;this.unknown=unknown;
            int identified=0;for(int n:lines.values()){if(n<0)throw new IllegalArgumentException();identified=Math.addExact(identified,n);}
            if(count<1||unknown<0||Math.addExact(identified,unknown)!=count)throw new IllegalArgumentException("Phase count");
        }
    }
    final Map<String,Phase> phases=new LinkedHashMap<>();
    void confirm(String id,Phase phase){if(id==null||id.isEmpty())throw new IllegalArgumentException();phases.put(id,phase);}
    int count(){int total=0;for(Phase p:phases.values())total=Math.addExact(total,p.count);return total;}
    int unknown(){int n=0;for(Phase p:phases.values())n=Math.addExact(n,p.unknown);return n;}
    Map<String,Integer> totals(){Map<String,Integer> totals=new LinkedHashMap<>();for(Phase p:phases.values())for(Map.Entry<String,Integer> e:p.lines.entrySet())totals.put(e.getKey(),Math.addExact(totals.getOrDefault(e.getKey(),0),e.getValue()));return totals;}
    boolean matches(Map<String,Integer> expected){return !phases.isEmpty()&&unknown()==0&&PicklistData.forComparison(expected,totals()).equals(expected);}
    static String csv(String value){String safe=value==null?"":value,trimmed=safe.trim();if(!trimmed.isEmpty()&&"=+@-".indexOf(trimmed.charAt(0))>=0)safe="'"+safe;return "\""+safe.replace("\"","\"\"")+"\"";}
}
