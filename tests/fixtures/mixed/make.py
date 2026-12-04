from PIL import Image, ImageDraw, ImageFont
import json
W,H=1600,2200
F="/usr/share/fonts/truetype/noto/NotoSansArabic-Regular.ttf"
head=ImageFont.truetype(F,30); font=ImageFont.truetype(F,40); foot=ImageFont.truetype(F,26)
HEADER="رواية تجريبية كبيرة"
SUBJ=["الرجل","الجار","الطفل","الشيخ","التاجر","المعلم","الصياد","الحارس"]
ACT1=["فتح النافذة ونظر إلى الشارع الطويل","أغلق الباب بهدوء وعاد إلى كرسيه","أخرج من جيبه ورقة قديمة وقرأها مرتين","وضع الكتاب على الطاولة أمامه وابتسم","رفع عينيه إلى السماء ثم أطرق طويلا","مشى في الحديقة حتى غابت الشمس","جلس قرب المدفأة يقلب أوراقه القديمة","كتب سطرا في دفتره ثم مسحه بيده"]
ACT2=["وكان المطر يضرب الزجاج كل حين","وكانت الريح تحرك الستائر ببطء","وسمع صوتا خافتا قادما من الغرفة المجاورة","ولاحظ أن الشاي قد برد منذ زمن","وتذكر وعدا قديما كان قد نسيه","وشعر أن النهار قد طال أكثر من المعتاد","ورأى ظلا يمر خلف النافذة المفتوحة","ووجد في جيب معطفه مفتاحا لا يعرفه"]
END=["ثم عاد إلى عمله وكأن شيئا لم يكن.","وابتسم لنفسه وقال إن الغد يحمل الجديد.","لكنه لم يقل شيئا وأكمل طريقه.","وعندها فهم ما كان يدور من حوله.","فقرر أن ينتظر حتى يهدأ كل شيء.","ثم نام ولم يستيقظ إلا على صوت الديك.","وكتب في آخر الصفحة ما حدث بالتفصيل.","وحمل عصاه وخرج قبل طلوع الفجر."]
def wrap(t,f,mw):
    out,cur=[],""
    for w in t.split(" "):
        c=(cur+" "+w).strip()
        if f.getlength(c)<=mw: cur=c
        else:
            if cur: out.append(cur)
            cur=w
    if cur: out.append(cur)
    return out
pages={}
for n in range(1,11):
    body=[f"{SUBJ[n%8]} {ACT1[n%8]}. {ACT2[(n+3)%8]} {END[n%8]}",
          f"{SUBJ[(n+5)%8]} {ACT1[(n+2)%8]}. {ACT2[(n+1)%8]} {END[(n+4)%8]}",
          f"{SUBJ[(n+2)%8]} {ACT1[(n+6)%8]}. {ACT2[(n+5)%8]} {END[(n+2)%8]}"]
    footnote=f"هامش: ملاحظة المؤلف عن صفحة رقم {n} في هذا الكتاب."
    pages[n]={"body":body,"footnote":footnote}
    img=Image.new("RGB",(W,H),"white"); d=ImageDraw.Draw(img)
    d.text((W//2,70),HEADER,font=head,fill=(60,60,60),anchor="ma")
    y=220
    for para in body:
        for line in wrap(para,font,W-280):
            d.text((W-140,y),line,font=font,fill="black",anchor="ra"); y+=95
        y+=40
    d.line((200,H-260,W-200,H-260),fill="black",width=2)
    d.text((W-140,H-220),footnote,font=foot,fill=(40,40,40),anchor="ra")
    img.save(f"/tmp/mix/page{n:02d}.png")
json.dump(pages,open("/tmp/mix/truth.json","w"),ensure_ascii=False)
print("made",len(pages))
