package com.bmd.scanner;

import java.util.*;

final class PicklistRevision {
    static PicklistData apply(PicklistData current,List<PicklistData.Page> incoming,int replacement){
        List<PicklistData.Page> pages=new ArrayList<>(current.pages);int first=pages.size();
        if(replacement>=0){if(replacement>=pages.size()||incoming.size()!=1||current.rows.stream().anyMatch(row->row.sourcePage<0))throw new IllegalArgumentException("Page ownership must be known before replacement");pages.set(replacement,incoming.get(0));}else pages.addAll(incoming);
        PicklistData next=PicklistData.parse(pages);List<PicklistData.Row> recognized=new ArrayList<>(next.rows);next.rows.clear();
        for(PicklistData.Row row:current.rows)if(replacement<0||row.sourcePage!=replacement)next.rows.add(row);
        for(PicklistData.Row row:recognized)if(replacement>=0?row.sourcePage==replacement:row.sourcePage>=first)next.rows.add(row);
        return next;
    }
}
