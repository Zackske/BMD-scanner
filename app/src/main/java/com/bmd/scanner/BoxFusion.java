package com.bmd.scanner;
import java.util.*;
import static com.bmd.scanner.ScanTracker.Detection;

/** One fixed box per session. Never infer a new box from a loss of focus. */
final class BoxFusion {
    private final Map<String,List<Integer>> ids=new HashMap<>();
    private List<Detection> previous=Collections.emptyList();
    private Map<Detection,Integer> last=new IdentityHashMap<>();
    private long time;
    private int next=1;
    int id(Detection d){return last.getOrDefault(d,0);}
    static float size(Detection d){return Math.max(.00001f,Math.min(d.right-d.left,d.bottom-d.top));}
    static boolean near(Detection a,Detection b,float dx,float dy,double limit){
        return a.value.equals(b.value)&&Math.hypot(a.x()-b.x()-dx,a.y()-b.y()-dy)<limit*Math.min(size(a),size(b));
    }
    List<GenericCode> collect(List<Detection> input,long now){
        List<GenericCode> out=new ArrayList<>();
        List<Detection> current=new ArrayList<>();
        for(Detection d:input){
            if(StockLedger.identify(d.value)==null){out.add(new GenericCode(d.value,d.kind));continue;}
            boolean duplicate=false;
            for(Detection e:current)if(near(d,e,0,0,.55)){duplicate=true;break;}
            if(!duplicate)current.add(d);
        }
        current.sort(Comparator.comparingDouble(Detection::y).thenComparingDouble(Detection::x));
        Map<Detection,Integer> assigned=new IdentityHashMap<>();
        Set<Integer> used=new HashSet<>();
        List<Float> xs=new ArrayList<>(),ys=new ArrayList<>();
        if(now-time<750)for(Detection d:current){
            for(Detection e:previous)if(near(d,e,0,0,.42)){
                xs.add(d.x()-e.x());ys.add(d.y()-e.y());break;
            }
        }
        Collections.sort(xs);Collections.sort(ys);
        float dx=xs.isEmpty()?0:xs.get(xs.size()/2),dy=ys.isEmpty()?0:ys.get(ys.size()/2);
        if(now-time<750)for(Detection d:current){
            for(Detection e:previous)if(near(d,e,dx,dy,.25)&&used.add(last.get(e))){
                assigned.put(d,last.get(e));break;
            }
        }
        boolean aligned=used.size()>=Math.max(4,.6*Math.max(previous.size(),current.size()));
        if(aligned && !assigned.isEmpty()){
            // A lateral shift by a label pitch can make a regular grid look stationary.
            // Do not join frames when unmatched points lie beyond the common area.
            float xmin=Float.MAX_VALUE,xmax=-Float.MAX_VALUE,ymin=Float.MAX_VALUE,ymax=-Float.MAX_VALUE;
            for(Detection d:assigned.keySet()){
                xmin=Math.min(xmin,d.x());xmax=Math.max(xmax,d.x());
                ymin=Math.min(ymin,d.y());ymax=Math.max(ymax,d.y());
            }
            boolean outsideOld=false,outsideNew=false;
            for(Detection d:current)if(!assigned.containsKey(d))
                outsideNew|=d.x()<xmin||d.x()>xmax||d.y()<ymin||d.y()>ymax;
            for(Detection e:previous)if(!used.contains(last.get(e)))
                outsideOld|=e.x()+dx<xmin||e.x()+dx>xmax||e.y()+dy<ymin||e.y()+dy>ymax;
            if(outsideOld&&outsideNew)aligned=false;
        }
        Set<Integer> reserved=new HashSet<>(used);
        if(aligned)reserved.addAll(last.values());
        for(Detection d:current){
            if(!assigned.containsKey(d)){
                List<Integer> pool=ids.computeIfAbsent(d.value,k->new ArrayList<>());
                int id=0;
                for(int candidate:pool)if(!reserved.contains(candidate)){id=candidate;break;}
                if(id==0){id=next++;pool.add(id);}
                assigned.put(d,id);reserved.add(id);
            }
            out.add(new GenericCode(d.value,d.kind));
        }
        if(aligned)for(Detection e:previous)if(!used.contains(last.get(e)))out.add(new GenericCode(e.value,e.kind));
        previous=current;last=assigned;time=now;
        return out;
    }
}

