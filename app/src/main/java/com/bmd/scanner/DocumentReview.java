package com.bmd.scanner;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import com.bmd.scanner.OrderIcon.Shape;
import org.json.*;
import java.util.*;

/** One last look at the current originals, independently of the packaging photos. */
final class DocumentReview {
    private final GuidedControlActivity a;
    Dialog review;
    DocumentPreview preview;

    DocumentReview(GuidedControlActivity activity){a=activity;}

    void close(){
        if(preview!=null)preview.dismiss();
        if(review!=null)review.dismiss();
    }

    private void upload(String type){
        close();
        a.openDocument(type);
    }

    void previewOrUpload(String type,JSONObject item){
        if(preview!=null&&preview.isShowing())return;
        JSONObject accepted=item==null?null:item.optJSONObject("accepted");
        JSONArray files=accepted==null?null:accepted.optJSONArray("files");
        if(files==null||files.length()==0){
            upload(type);
            return;
        }
        preview=new DocumentPreview(a,type,files,()->upload(type));
        preview.setOnDismissListener(d->{if(preview==d)preview=null;});
        preview.present();
    }

    static void present(GuidedControlActivity a,Dialog dialog,View content,int height){
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(.75f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        int width=Math.min(a.dp(460),a.getWindow().getDecorView().getWidth()-a.dp(24));
        window.setLayout(width,height);
    }

    void show()throws Exception{
        if(review!=null&&review.isShowing())return;
        Set<String> types=OrderRequirements.checklist(a.order.data);
        Set<String> required=OrderRequirements.requiredTypes(a.order.data.getJSONArray("required"));
        Map<String,JSONObject> documents=OrderRequirements.documents(a.order.data);
        JSONObject customer=OrderRequirements.customerFor(a.customers,a.order.data);
        boolean ready=a.documentsReady();
        String basis=GuidedChecks.basis(a.order,"signature_stamp");
        LinearLayout form=a.column();
        form.setPadding(a.dp(14),a.dp(9),a.dp(14),a.dp(12));
        TextView heading=a.text(a.s("doc_review"),20,true);
        form.addView(heading);
        TextView order=a.text(a.order.data.optString("customerName")+"  ·  "+a.order.data.optString("reference"),14,true);
        order.setTextColor(0xffffcf66);
        form.addView(order);
        TextView status=a.text("",13,true);
        status.setTag("review-progress");
        status.setTextColor(ready?0xff66eac1:0xffffc963);
        form.addView(status);
        int done=0,total=0;
        for(String type:types){
            JSONObject item=documents.get(type);
            boolean attached=item!=null&&a.hasEvidence(type);
            boolean optional=!required.contains(type)&&item==null;
            boolean na=attached&&item.optBoolean("notApplicable");
            DocumentMarks marks=na?DocumentMarks.NONE:OrderRequirements.marks(customer,type);
            DocumentMarks checked=attached?DocumentMarks.read(item.optString("markConfirmed")):DocumentMarks.NONE;
            boolean complete=attached&&checked.covers(marks);
            if(!optional)total++;
            if(complete)done++;
            String name=OrderRequirements.documentName(a.words,type);
            if(type.equals("invoice")&&a.order.data.has("invoiceNumber"))name+="  "+a.order.data.optString("invoiceNumber");
            String detail;
            if(na)detail=a.s("wf_na");
            else if(!attached)detail=a.s(optional?"doc_optional":"wf_missing");
            else{
                List<String> checks=new ArrayList<>();
                if(marks.stamp)checks.add((checked.stamp?"✓ ":"○ ")+a.s("doc_column_stamp"));
                if(marks.signature)checks.add((checked.signature?"✓ ":"○ ")+a.s("doc_column_signature"));
                int count=item.getJSONObject("accepted").getJSONArray("files").length();
                detail=checks.isEmpty()?a.s("saved"):String.join("    ",checks);
                if(count>1)detail=count+" ×  "+detail;
            }
            row(form,type,item,name,detail,complete,optional);
        }
        status.setText(done+" / "+total+"  ·  "+a.s(ready?"gc_documents":"wf_missing"));
        CheckBox confirm=new CheckBox(a);
        confirm.setText(a.s("gc_check_document_order"));
        confirm.setTextColor(ThemeSkin.active.text);
        confirm.setTextSize(13);
        confirm.setPadding(a.dp(6),a.dp(6),a.dp(4),a.dp(6));
        confirm.setButtonTintList(ColorStateList.valueOf(ThemeSkin.active.accent));
        confirm.setTag("guided-check-document_order");
        confirm.setMinHeight(a.dp(48));
        confirm.setEnabled(ready);
        confirm.setAlpha(ready?1:.55f);
        form.addView(confirm);
        EditText reviewer=new EditText(a);
        reviewer.setTag("review-operator");
        reviewer.setSingleLine();
        reviewer.setTextSize(14);
        reviewer.setTextColor(ThemeSkin.active.text);
        reviewer.setHintTextColor(ThemeSkin.active.secondary);
        reviewer.setHint(a.s("wf_reviewer"));
        reviewer.setText(a.order.data.optString("operator"));
        reviewer.setMinHeight(a.dp(44));
        reviewer.setBackgroundTintList(ColorStateList.valueOf(0xff5297ac));
        TextView caption=a.text(a.s("wf_reviewer"),11,false);
        caption.setTextColor(ThemeSkin.active.secondary);
        caption.setPadding(a.dp(6),a.dp(4),0,0);
        if(ready){form.addView(caption);form.addView(reviewer);}
        LinearLayout actions=new LinearLayout(a);
        TextView back=a.button(a.s("back"),"review-back",()->review.dismiss());
        actions.addView(back,new LinearLayout.LayoutParams(0,-2,1));
        TextView next=a.button(a.s("doc_forward"),"review-continue",()->{
            if(!ready||!confirm.isChecked())return;
            String who=reviewer.getText().toString().trim();
            if(who.isEmpty()){reviewer.setError(a.s("wf_reviewer"));reviewer.requestFocus();return;}
            try{
                OrderDossier current=OrderDossier.load(a,a.orderId);
                if(!basis.equals(GuidedChecks.basis(current,"signature_stamp"))){
                    review.dismiss();
                    a.refresh();
                    show();
                    return;
                }
                GuidedChecks.confirm(current,Arrays.asList("document_order","signature_stamp"),who);
                review.dismiss();
                a.page="box";
                a.refresh();
            }catch(Exception e){a.error(e);}
        });
        next.setEnabled(false);
        next.setAlpha(.48f);
        confirm.setOnCheckedChangeListener((v,on)->{
            next.setEnabled(ready&&on);
            next.setAlpha(next.isEnabled()?1:.48f);
            v.setBackground(on?a.panel(true,false):null);
        });
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,2);
        size.setMarginStart(a.dp(7));
        actions.addView(next,size);
        actions.setPadding(0,a.dp(8),0,0);
        form.addView(actions);
        ScrollView scroll=new ScrollView(a);
        scroll.setBackground(a.panel(false,false));
        scroll.addView(form);
        review=new Dialog(a);
        review.setOnDismissListener(d->{if(review==d)review=null;});
        present(a,review,scroll,ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void row(LinearLayout form,String type,JSONObject item,String title,String detail,boolean done,boolean optional){
        int color=done?0xff66eac1:optional?ThemeSkin.active.secondary:0xffffc963;
        LinearLayout row=new LinearLayout(a);
        row.setTag("review-"+type);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(a.dp(48));
        row.setPadding(a.dp(5),a.dp(3),a.dp(4),a.dp(3));
        ImageView icon=new ImageView(a);
        icon.setImageDrawable(new OrderIcon(done?Shape.DONE:Shape.OPEN,color));
        row.addView(icon,new LinearLayout.LayoutParams(a.dp(20),a.dp(20)));
        LinearLayout labels=a.column();
        TextView name=a.text(title,14,true);
        name.setPaddingRelative(a.dp(10),0,0,0);
        labels.addView(name);
        TextView sub=a.text(detail,11,false);
        sub.setPaddingRelative(a.dp(10),a.dp(1),0,0);
        sub.setTextColor(done?ThemeSkin.active.secondary:color);
        labels.addView(sub);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        ImageView arrow=new ImageView(a);
        arrow.setImageDrawable(new OrderIcon(Shape.NEXT,ThemeSkin.active.accent));
        if(form.getResources().getConfiguration().getLayoutDirection()==View.LAYOUT_DIRECTION_RTL)arrow.setScaleX(-1);
        row.addView(arrow,new LinearLayout.LayoutParams(a.dp(20),a.dp(20)));
        row.setFocusable(true);
        row.setOnClickListener(v->previewOrUpload(type,item));
        form.addView(row);
        View divider=new View(a);
        divider.setBackgroundColor(0x4470bad1);
        form.addView(divider,new LinearLayout.LayoutParams(-1,a.dp(1)));
    }
}
