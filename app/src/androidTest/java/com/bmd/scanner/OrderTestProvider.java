package com.bmd.scanner;

import android.database.*;
import android.os.*;
import android.provider.*;
import java.io.*;
import java.util.*;

/** Test APK only: a real DocumentsProvider with a deterministic interrupted-write case. */
public class OrderTestProvider extends DocumentsProvider {
    private File root;private boolean failNext;
    @Override public boolean onCreate(){root=new File(getContext().getCacheDir(),"company-folder");root.mkdirs();getContext().grantUriPermission("com.bmd.scanner",android.provider.DocumentsContract.buildTreeDocumentUri("com.bmd.scanner.test.orders","root"),android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION|android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION|android.content.Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);return true;}
    private File file(String id)throws FileNotFoundException{try{if(!id.equals("root")&&!id.startsWith("root/"))throw new IOException();File f=id.equals("root")?root:new File(root,id.substring(5));if(!f.getCanonicalPath().startsWith(root.getCanonicalPath()))throw new IOException();return f;}catch(Exception e){throw new FileNotFoundException();}}
    private static String mime(String name){return name.endsWith(".json")?"application/json":name.endsWith(".html")?"text/html":name.endsWith(".csv")?"text/csv":"application/octet-stream";}
    private String id(File file){return file.equals(root)?"root":"root/"+root.toPath().relativize(file.toPath()).toString().replace('\\','/');}
    private static String[] columns(){return new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_FLAGS,DocumentsContract.Document.COLUMN_SIZE};}
    private void row(MatrixCursor cursor,File file){MatrixCursor.RowBuilder r=cursor.newRow();for(String column:cursor.getColumnNames()){switch(column){case DocumentsContract.Document.COLUMN_DOCUMENT_ID:r.add(id(file));break;case DocumentsContract.Document.COLUMN_DISPLAY_NAME:r.add(file.getName());break;case DocumentsContract.Document.COLUMN_MIME_TYPE:r.add(file.isDirectory()?DocumentsContract.Document.MIME_TYPE_DIR:mime(file.getName()));break;case DocumentsContract.Document.COLUMN_FLAGS:r.add(file.isDirectory()?DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE:DocumentsContract.Document.FLAG_SUPPORTS_WRITE);break;case DocumentsContract.Document.COLUMN_SIZE:r.add(file.length());break;default:r.add(null);}}}
    @Override public Cursor queryRoots(String[] projection){MatrixCursor result=new MatrixCursor(new String[]{DocumentsContract.Root.COLUMN_ROOT_ID,DocumentsContract.Root.COLUMN_DOCUMENT_ID,DocumentsContract.Root.COLUMN_TITLE,DocumentsContract.Root.COLUMN_FLAGS});result.addRow(new Object[]{"root","root","Synthetic company folder",DocumentsContract.Root.FLAG_SUPPORTS_CREATE});return result;}
    @Override public Cursor queryDocument(String id,String[] projection)throws FileNotFoundException{MatrixCursor result=new MatrixCursor(projection==null?columns():projection);File f=file(id);if(!f.exists())throw new FileNotFoundException();row(result,f);return result;}
    @Override public Cursor queryChildDocuments(String parent,String[] projection,String sort)throws FileNotFoundException{MatrixCursor result=new MatrixCursor(projection==null?columns():projection);File[] files=file(parent).listFiles();if(files==null)throw new FileNotFoundException();for(File f:files)row(result,f);return result;}
    @Override public String createDocument(String parent,String mime,String name)throws FileNotFoundException{try{if(name.contains("/")||name.equals(".."))throw new IOException();File f=new File(file(parent),name);if(f.exists())throw new IOException("Conflict");if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)){if(!f.mkdir())throw new IOException();}else if(!f.createNewFile())throw new IOException();return id(f);}catch(Exception e){throw new FileNotFoundException(e.toString());}}
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException{if(failNext&&mode.contains("w")&&id.endsWith("telling.csv")){failNext=false;throw new FileNotFoundException("Synthetic interrupted transfer");}return ParcelFileDescriptor.open(file(id),ParcelFileDescriptor.parseMode(mode));}
    @Override public boolean isChildDocument(String parent,String child){return child.startsWith(parent+"/");}
    @Override public Bundle call(String method,String arg,Bundle extras){Bundle result=super.call(method,arg,extras);if(result!=null)return result;if(method.equals("fail-next")){failNext=true;return new Bundle();}return null;}
}
