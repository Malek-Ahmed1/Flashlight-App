package com.kaboasnova.flashlight;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

public final class LanguageManager {
    private static final String PREFS = "kaboas_nova_tools";
    private static final String KEY = "app_language";
    private LanguageManager() {}

    public static String getLanguage(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, "en");
    }

    public static void setLanguage(Context context, String language) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, "ar".equals(language) ? "ar" : "en").apply();
    }

    public static String t(Context context, String value) {
        if (!"ar".equals(getLanguage(context)) || value == null) return value;
        switch (value) {
            case "KABOAS NOVA  •  STUDIO": return "كابواس نوفا • الاستوديو";
            case "Create. Edit. Organize.": return "أنشئ. حرّر. نظّم.";
            case "A private workspace for your media, documents and everyday tools.": return "مساحة خاصة لوسائطك ومستنداتك وأدواتك اليومية.";
            case "CREATIVE STUDIOS": return "استوديوهات الإبداع";
            case "BOOKS & DOCUMENTS": return "الكتب والمستندات";
            case "PRODUCTIVITY": return "الإنتاجية";
            case "APP SETTINGS": return "إعدادات التطبيق";
            case "Photo Studio": return "استوديو الصور";
            case "Edit images": return "تحرير الصور";
            case "Video Studio": return "استوديو الفيديو";
            case "Trim & export": return "قص وتصدير";
            case "PDF Reader": return "قارئ PDF";
            case "Built-in offline reader": return "قارئ داخلي دون إنترنت";
            case "Word Reader": return "قارئ Word";
            case "Built-in DOCX text reader": return "قارئ DOCX داخلي";
            case "Calculator": return "الآلة الحاسبة";
            case "Expression & percentage": return "عمليات حسابية ونسب مئوية";
            case "Notes": return "الملاحظات";
            case "Multi-note auto-save": return "ملاحظات متعددة وحفظ تلقائي";
            case "Calendar": return "التقويم";
            case "Local events": return "أحداث محلية";
            case "Weather": return "الطقس";
            case "Live city forecast": return "توقعات الطقس للمدينة";
            case "Audio Recorder": return "مسجل الصوت";
            case "Record & replay privately": return "تسجيل وتشغيل داخل التطبيق";
            case "Screen Recorder": return "مسجل الشاشة";
            case "Capture your screen": return "تسجيل شاشة الهاتف";
            case "Language  •  English / العربية": return "اللغة • English / العربية";
            case "Settings": return "الإعدادات";
            case "Application language": return "لغة التطبيق";
            case "English is the default language. Choose Arabic to switch the app language.": return "الإنجليزية هي اللغة الافتراضية. اختر العربية لتغيير لغة التطبيق.";
            case "The language choice is saved on this device.": return "يتم حفظ اختيار اللغة على هذا الجهاز.";
            case "My Notes": return "ملاحظاتي";
            case "Edit Note": return "تعديل الملاحظة";
            case "Search notes...": return "ابحث في الملاحظات...";
            case "＋ New note": return "＋ ملاحظة جديدة";
            case "No notes yet. Create your first note.": return "لا توجد ملاحظات. أنشئ أول ملاحظة.";
            case "No matching notes.": return "لا توجد نتائج مطابقة.";
            case "Delete note": return "حذف الملاحظة";
            case "Back to all notes": return "العودة إلى كل الملاحظات";
            case "Kaboas Calendar": return "تقويم كابواس";
            case "Choose date": return "اختر التاريخ";
            case "＋ Save event": return "＋ حفظ الحدث";
            case "Your events": return "أحداثك";
            case "No events yet.": return "لا توجد أحداث حتى الآن.";
            case "Image Editor": return "محرر الصور";
            case "Choose image": return "اختر صورة";
            case "Rotate 90°": return "تدوير 90°";
            case "Black & white": return "أبيض وأسود";
            case "Save edited image": return "حفظ الصورة المعدلة";
            case "Add text overlay": return "إضافة نص إلى الصورة";
            case "Video Editor": return "محرر الفيديو";
            case "Choose video": return "اختر فيديو";
            case "Trim video and export MP4": return "قص الفيديو وتصديره MP4";
            case "Get weather": return "عرض الطقس";
            case "Studio Library": return "مكتبة الاستوديو";
            case "Saved projects": return "المشروعات المحفوظة";
            case "Saved edits stay inside Kaboas Nova until you export them.": return "تظل التعديلات محفوظة داخل كابواس نوفا حتى تصديرها.";
            case "No saved projects yet. Edit a photo, export a video or record audio first.": return "لا توجد مشروعات بعد. عدّل صورة أو صدّر فيديو أو سجّل صوتًا أولًا.";
            case "Export to phone": return "تصدير إلى الهاتف";
            case "Screen & Voice": return "تسجيل الشاشة والصوت";
            case "Screen and voice capture": return "تسجيل الشاشة والصوت";
            case "Compass & Qibla": return "البوصلة والقبلة";
            case "Direction to the Kaaba": return "اتجاه الكعبة";
            case "Voice Effects": return "مؤثرات الصوت";
            case "Change recorded voice": return "تغيير الصوت المسجل";
            case "Mirror horizontally": return "عكس أفقي";
            case "Crop to square": return "قص مربع";
            case "Increase brightness": return "زيادة السطوع";
            case "Decrease brightness": return "تقليل السطوع";
            case "Sepia photo filter": return "فلتر سيبيا";
            case "Boost color": return "تعزيز الألوان";
            case "Enter text to place on image": return "اكتب النص الذي تريد إضافته للصورة";
            case "Add": return "إضافة";
            case "Recordings and edited files": return "التسجيلات والملفات المعدلة";
            case "RECORD & IMPORT": return "تسجيل واستيراد";
            case "MY LIBRARY": return "مكتبتي";
            case "COMPASS & QIBLA": return "البوصلة والقبلة";
            case "START SCREEN RECORDING": return "بدء تسجيل الشاشة";
            case "STOP SCREEN RECORDING": return "إيقاف تسجيل الشاشة";
            case "START VOICE RECORDING": return "بدء تسجيل الصوت";
            case "STOP VOICE RECORDING": return "إيقاف تسجيل الصوت";
            case "OPEN RECORDINGS LIBRARY": return "فتح مكتبة التسجيلات";
            case "CHANGE VOICE OF SELECTED FILE": return "تغيير صوت الملف المحدد";
            case "CALCULATE QIBLA": return "حساب اتجاه القبلة";
            case "DOCX Text Editor": return "محرر نصوص DOCX";
            case "Text-only editing: saving creates a clean DOCX copy. Original formatting, tables and images are not preserved.": return "تحرير النص فقط: سيتم حفظ نسخة DOCX جديدة. لن يتم الاحتفاظ بالتنسيق الأصلي أو الجداول أو الصور.";
            case "Document text": return "نص المستند";
            case "Save edited DOCX copy": return "حفظ نسخة DOCX المعدلة";
            case "Previous": return "السابق";
            case "Next": return "التالي";
            case "Go to page": return "انتقل إلى صفحة";
            case "Cancel": return "إلغاء";
            case "Open": return "فتح";
            case "Enter a valid page number.": return "أدخل رقم صفحة صحيحًا.";
            case "Unable to read this PDF.": return "تعذر قراءة ملف PDF.";
            case "Page could not be rendered.": return "تعذر عرض الصفحة.";
            case "Ready to record": return "جاهز للتسجيل";
            case "●  Start recording": return "●  بدء التسجيل";
            case "■  Stop and save": return "■  إيقاف وحفظ";
            case "▶  Play latest recording": return "▶  تشغيل آخر تسجيل";
            case "Export recording to phone": return "تصدير التسجيل إلى الهاتف";
            case "Recordings are saved privately inside Kaboas Nova. Android microphone permission is required.": return "تُحفظ التسجيلات داخل كابواس نوفا. يلزم السماح باستخدام الميكروفون.";
            case "Could not start recording. Check microphone access.": return "تعذر بدء التسجيل. تحقق من إذن الميكروفون.";
            case "Recording failed.": return "فشل التسجيل.";
            case "Recording was too short. Try again.": return "مدة التسجيل قصيرة جدًا. حاول مرة أخرى.";
            case "No saved recording yet.": return "لا يوجد تسجيل محفوظ بعد.";
            case "Playback finished.": return "انتهى التشغيل.";
            case "Playing latest recording…": return "يتم تشغيل آخر تسجيل…";
            case "Could not play the saved recording.": return "تعذر تشغيل التسجيل المحفوظ.";
            case "Microphone permission was not granted.": return "لم يتم منح إذن الميكروفون.";
            case "Edited DOCX copy saved.": return "تم حفظ نسخة DOCX المعدلة.";
            default: return value;
        }
    }

    public static Context wrap(Context base) {
        String language = getLanguage(base);
        Locale locale = new Locale(language);
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }
}
