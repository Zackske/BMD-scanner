package com.bmd.scanner;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.function.Consumer;

/** Final review of the picklist before attaching it to this customer's dossier. */
final class PicklistReviewer extends Dialog {
    private static final int FILL=ViewGroup.LayoutParams.MATCH_PARENT, WRAP=ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int WHITE=0xfff7fcff, LIGHT=0xffc7deef, MINT=0xff61f3c3, CYAN=0xff7beeff;
    private final PicklistActivity a;
    private final EditText name;
    private final Consumer<String> confirm;

    PicklistReviewer(PicklistActivity owner,String customer,Bitmap country,String picklist,
                     String order,String operator,Consumer<String> confirm){
        super(owner);
        a=owner;
        this.confirm=confirm;
        name=new EditText(a);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout stage=new FrameLayout(a);
        LinearLayout shell=group(true);
        GradientDrawable edge=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xffbbfaff,0xff5d96c4,0xff285375,0xff6fa4c4});
        edge.setCornerRadius(dp(24));
        shell.setBackground(edge);
        pad(shell,1,1);
        LinearLayout body=group(true);
        body.setBackground(shape(23,0,0xff18496b,0xff0b3052,0xff041d35,0xff00172d));
        body.setPadding(dp(14),dp(55),dp(14),dp(18));
        row(body,header(),0);
        row(body,customerRow(customer,country),14);
        if(!picklist.isEmpty()||!order.isEmpty()){
            LinearLayout refs=group(false);
            if(!picklist.isEmpty())reference(refs,a.s("pl_picklist"),picklist);
            if(!order.isEmpty())reference(refs,a.s("wf_order"),order);
            row(body,refs,13);
        }
        View divider=new View(a);
        divider.setBackgroundColor(0xff29516c);
        LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(FILL,dp(1));
        line.topMargin=dp(13);
        body.addView(divider,line);
        row(body,confirmation(),14);
        row(body,input(operator),14);
        LinearLayout actions=group(false);
        fill(actions,button(false),.40f);
        space(actions,10);
        fill(actions,button(true),.60f);
        row(body,actions,14);
        row(shell,body,0);
        FrameLayout.LayoutParams inset=new FrameLayout.LayoutParams(FILL,WRAP);
        inset.topMargin=dp(44);
        stage.addView(shell,inset);
        FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(dp(94),dp(94),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        stage.addView(new Badge(a),badge);
        ScrollView scroll=new ScrollView(a){
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                // Leave both actions above the keyboard before resorting to scrolling.
                boolean compact=MeasureSpec.getMode(heightSpec)!=MeasureSpec.UNSPECIFIED
                        &&MeasureSpec.getSize(heightSpec)<dp(490);
                int diameter=dp(compact?54:94);
                if(badge.height!=diameter){
                    badge.width=badge.height=diameter;
                    inset.topMargin=dp(compact?24:44);
                    body.setPadding(dp(14),dp(compact?30:55),dp(14),dp(compact?12:18));
                    stage.forceLayout();
                }
                super.onMeasure(widthSpec,heightSpec);
            }
            @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
                super.onSizeChanged(w,h,oldW,oldH);
                if(name.isFocused()&&h<oldH)post(()->scrollTo(0,stage.getHeight()-getHeight()));
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(stage);
        setContentView(scroll);
        setCanceledOnTouchOutside(true);
        Window window=getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setDimAmount(.69f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        window.setGravity(Gravity.CENTER);
        window.setTitle(a.s("pl_confirm_title"));
    }

    @Override protected void onStart(){
        super.onStart();
        int width=a.getWindow().getDecorView().getWidth();
        if(width<=0)width=a.getResources().getDisplayMetrics().widthPixels;
        getWindow().setLayout(Math.min(dp(490),width-dp(24)),WRAP);
    }

    private int dp(float v){return Math.round(v*a.getResources().getDisplayMetrics().density);}
    private LinearLayout group(boolean column){
        LinearLayout l=new LinearLayout(a);
        l.setOrientation(column?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        return l;
    }
    private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private void row(LinearLayout parent,View child,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(FILL,WRAP);
        lp.topMargin=dp(margin);
        parent.addView(child,lp);
    }
    private void fill(LinearLayout line,View child,float weight){
        line.addView(child,new LinearLayout.LayoutParams(0,WRAP,weight));
    }
    private void space(LinearLayout l,int gap){l.addView(new Space(a),dp(gap),dp(1));}
    private GradientDrawable shape(int radius,int edge,int... colours){
        GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colours);
        bg.setCornerRadius(dp(radius));
        if(edge!=0)bg.setStroke(dp(1),edge);
        return bg;
    }
    private TextView text(String label,float size,int weight,int colour){
        TextView t=new TextView(a);
        t.setText(label);
        t.setTextColor(colour);
        t.setTextSize(size);
        t.setTypeface(ReferenceArt.face(a,false,weight));
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        return t;
    }
    private HeaderWordmark header(){
        String title=a.s("pl_confirm_title");
        HeaderWordmark heading=new HeaderWordmark(a);
        heading.setText(title);
        heading.useHomeRules();
        heading.useReadableText();
        heading.setIncludeFontPadding(false);
        heading.setTypeface(ReferenceArt.menuFace(a,title));
        heading.setTextSize(23);
        heading.setGravity(Gravity.CENTER);
        pad(heading,0,8);
        return heading;
    }
    private ImageView icon(OrderIcon.Shape shape,int colour){
        ImageView image=new ImageView(a);
        image.setImageDrawable(new OrderIcon(shape,colour));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }
    private LinearLayout customerRow(String customer,Bitmap country){
        LinearLayout tile=group(true);
        tile.setBackground(shape(16,0xff306588,0xff123f5b,0xff0b304b));
        pad(tile,7,8);
        LinearLayout identity=group(false);
        if(country!=null){
            ImageView map=new ImageView(a);
            map.setImageBitmap(country);
            map.setScaleType(ImageView.ScaleType.FIT_CENTER);
            identity.addView(map,dp(36),dp(32));
            space(identity,5);
        }
        identity.addView(text(customer,18,880,WHITE),WRAP,WRAP);
        row(tile,identity,0);
        TextView count=new TextView(a);
        count.setIncludeFontPadding(false);
        count.setTag("reviewer-total");
        a.bindReviewTotal(count);
        row(tile,count,3);
        return tile;
    }
    private void reference(LinearLayout line,String label,String value){
        if(line.getChildCount()>0){
            View divider=new View(a);
            divider.setBackgroundColor(0xff3c647e);
            line.addView(divider,dp(1),dp(33));
        }
        LinearLayout col=group(true);
        row(col,text(label,12,700,LIGHT),0);
        row(col,text(value,17,870,WHITE),1);
        fill(line,col,1);
    }
    private LinearLayout confirmation(){
        LinearLayout line=group(false);
        line.addView(icon(OrderIcon.Shape.DONE,MINT),dp(21),dp(21));
        space(line,10);
        TextView ack=text(a.s("pl_ack"),13,620,LIGHT);
        ack.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        ack.setLineSpacing(dp(2),1);
        fill(line,ack,1);
        return line;
    }
    private LinearLayout input(String start){
        LinearLayout box=group(false);
        box.setMinimumHeight(dp(54));
        StateListDrawable outline=new StateListDrawable();
        outline.addState(new int[]{android.R.attr.state_focused},shape(14,CYAN,0xff01182c,0xff082940));
        outline.addState(new int[]{},shape(14,0xff7aabc9,0xff021a2f,0xff041f37));
        box.setAddStatesFromChildren(true);
        box.setBackground(outline);
        pad(box,14,0);
        box.addView(icon(OrderIcon.Shape.REVIEWER,CYAN),dp(22),dp(22));
        space(box,11);
        name.setBackground(null);
        name.setSingleLine();
        name.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PERSON_NAME|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setImeOptions(EditorInfo.IME_ACTION_DONE);
        name.setHint(a.s("wf_reviewer"));
        name.setHintTextColor(0xffabc8dd);
        name.setTextColor(WHITE);
        name.setTextSize(16);
        name.setTypeface(ReferenceArt.face(a,false,620));
        name.setText(start);
        name.setSelection(name.length());
        name.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        name.setMinHeight(dp(52));
        pad(name,0,5);
        name.setTag("reviewer-name");
        name.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            submit();
            return true;
        });
        fill(box,name,1);
        box.setOnClickListener(v->{
            name.requestFocus();
            a.getSystemService(InputMethodManager.class).showSoftInput(name,0);
        });
        return box;
    }
    private void submit(){
        String value=name.getText().toString().trim();
        if(value.isEmpty()){
            name.requestFocus();
            name.setError(a.s("wf_reviewer"));
            return;
        }
        if(!isShowing())return;
        dismiss();
        confirm.accept(value);
    }
    private LinearLayout button(boolean primary){
        LinearLayout button=group(false);
        int ink=primary?0xff032035:WHITE;
        GradientDrawable normal=primary?shape(15,0xffb5fbff,0xffb2f8ff,0xff73eaf7,0xff34cde9)
                :shape(15,0xff3d6c89,0xff103650,0xff0a2b44);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffffff),normal,null));
        button.setMinimumHeight(dp(50));
        pad(button,8,9);
        if(primary){
            button.addView(icon(OrderIcon.Shape.CHECK,ink),dp(21),dp(21));
            space(button,8);
        }
        button.addView(text(a.s(primary?"done":"back"),16,880,ink),WRAP,WRAP);
        button.setFocusable(true);
        button.setTag(primary?"reviewer-confirm":"reviewer-cancel");
        button.setOnClickListener(v->{if(primary)submit();else dismiss();});
        return button;
    }

    private static final class Badge extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Badge(Context context){
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        private void metal(Canvas c,float x,float y,float r,int... stops){
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(x-r*.35f,y-r,x+r*.35f,y+r,stops,null,Shader.TileMode.CLAMP));
            c.drawCircle(x,y,r,p);
        }
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/112f,getHeight()/112f);
            metal(c,56,56,52,0xff427b99,0xff023052,0xff00162a);
            metal(c,56,56,50,0xffffffff,0xffa4def7,0xff4488b9,0xffdffaff,0xff7593b4);
            metal(c,56,56,47,0xff032440,0xff027394);
            metal(c,56,56,45,0xff396988,0xff0a3b5f,0xff031c39,0xff093657);
            p.setShader(null);
            p.setColor(0x20ffffff);
            c.drawArc(12,12,100,100,204,132,false,p);
            int[] silver={0xffffffff,0xffe6f5ff,0xff90b6d5,0xff6285b3,0xffd4eeff};
            p.setShader(new LinearGradient(37,56,42,87,silver,null,Shader.TileMode.CLAMP));
            Path person=new Path();
            person.moveTo(27,78);
            person.cubicTo(27,50,82,50,82,78);
            person.cubicTo(82,88,27,88,27,78);
            person.close();
            c.drawPath(person,p);
            p.setShader(null);
            p.setColor(0xff001932);
            c.drawCircle(54,41,17.2f,p);
            p.setShader(new RadialGradient(48,33,25,
                    new int[]{0xffffffff,0xffebfbff,0xffa5c1df,0xff547aa5,0xffc7e9fa},null,Shader.TileMode.CLAMP));
            c.drawCircle(54,41,15.2f,p);
            metal(c,84,84,20,0xff103550,0xff001326);
            metal(c,84,84,18,0xffcbfff1,0xff4bffd1,0xff1bc68e);
            metal(c,84,84,16,0xff21bfa0,0xff087e69,0xff054f51);
            p.setShader(null);
            p.setStrokeWidth(4);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xffddfff7);
            Path tick=new Path();
            tick.moveTo(76,84);tick.lineTo(81,89);tick.lineTo(92,78);
            c.drawPath(tick,p);
        }
    }
}
