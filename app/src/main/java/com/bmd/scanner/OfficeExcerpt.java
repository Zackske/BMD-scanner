package com.bmd.scanner;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** A bounded, read-only excerpt. Never evaluates spreadsheet formulas or follows external links. */
final class OfficeExcerpt {
    private static final int LIMIT=16000;
    private static final int MAX_XML=4*1024*1024;

    static String read(File file,String mime)throws Exception{
        if(mime.startsWith("text/")){
            try(Reader in=new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8)){
                char[] buf=new char[LIMIT+1];
                int end=0;
                while(end<buf.length){
                    int n=in.read(buf,end,buf.length-end);
                    if(n<0)break;
                    end+=n;
                }
                return excerpt(new String(buf,0,end));
            }
        }
        try(ZipFile zip=new ZipFile(file)){
            if(mime.contains("wordprocessingml"))return parse(zip,"word/document.xml",null);
            if(!mime.contains("spreadsheetml"))throw new IOException("Format");
            List<String> strings=new ArrayList<>();
            if(zip.getEntry("xl/sharedStrings.xml")!=null)parse(zip,"xl/sharedStrings.xml",strings);
            String sheet="xl/worksheets/sheet1.xml";
            if(zip.getEntry(sheet)==null)sheet=zip.stream().map(ZipEntry::getName)
                    .filter(n->n.matches("xl/worksheets/[^/]+[.]xml")).sorted().findFirst()
                    .orElseThrow(()->new IOException("No sheet"));
            return parse(zip,sheet,strings);
        }
    }

    private static String excerpt(String value)throws IOException{
        if(value.trim().isEmpty())throw new IOException("Empty preview");
        return value.length()>LIMIT?value.substring(0,LIMIT)+"…":value.trim();
    }

    private static String parse(ZipFile zip,String path,List<String> strings)throws Exception{
        ZipEntry entry=zip.getEntry(path);
        if(entry==null||entry.getSize()<0||entry.getSize()>MAX_XML)throw new IOException("Preview limit");
        boolean shared=path.equals("xl/sharedStrings.xml");
        StringBuilder text=new StringBuilder(),cell=new StringBuilder();
        try(InputStream in=zip.getInputStream(entry)){
            XmlPullParser xml=Xml.newPullParser();
            xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
            xml.setInput(in,null);
            String type="";
            boolean value=false;
            for(int event=xml.nextToken();event!=XmlPullParser.END_DOCUMENT;event=xml.nextToken()){
                if(event==XmlPullParser.DOCDECL||Thread.currentThread().isInterrupted())throw new IOException("XML");
                String name=xml.getName();
                if(event==XmlPullParser.START_TAG){
                    if("c".equals(name))type=xml.getAttributeValue(null,"t");
                    if("t".equals(name)||"v".equals(name))value=true;
                    if("tab".equals(name))text.append("    ");
                }else if(value&&(event==XmlPullParser.TEXT||event==XmlPullParser.CDSECT||event==XmlPullParser.ENTITY_REF)){
                    (strings==null?text:cell).append(xml.getText());
                }else if(event==XmlPullParser.END_TAG){
                    if("t".equals(name)||"v".equals(name))value=false;
                    if(shared&&"si".equals(name)){
                        strings.add(cell.toString());
                        cell.setLength(0);
                        if(strings.size()>50000)throw new IOException("Shared string limit");
                    }else if("c".equals(name)&&strings!=null){
                        String content=cell.toString().trim();
                        if(!content.isEmpty()){
                            if("s".equals(type))content=strings.get(Integer.parseInt(content));
                            if(text.length()>0&&text.charAt(text.length()-1)!='\n')text.append("   |   ");
                            text.append(content);
                        }
                        cell.setLength(0);
                    }else if("p".equals(name)||"row".equals(name)||"br".equals(name))text.append('\n');
                }
                if(text.length()>LIMIT)break;
            }
        }
        return shared?"":excerpt(text.toString());
    }
}
