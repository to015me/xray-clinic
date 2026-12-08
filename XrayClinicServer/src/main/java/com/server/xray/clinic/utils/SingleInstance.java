package com.server.xray.clinic.utils;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;

/**
 * يمنع تشغيل أكثر من نسخة واحدة من التطبيق على الجهاز نفسه.
 *
 * السبب: تهيئة قاعدة البيانات قد تستغرق ثوانيَ عند أول تشغيل، فيظن المستخدم أن
 * النقر لم ينجح وينقر الأيقونة ثانية. النسخة الثانية تفشل في حجز المنفذ 9999
 * وتعرض رسالة، لكنها تكون قد فتحت **نفس ملف قاعدة البيانات** باتصال مستقل
 * وواجهة كاملة تظن أنها تملكه — عمليتان تكتبان نفس الملف.
 *
 * القفل على ملف: يحرّره نظام التشغيل عند انتهاء العملية مهما كانت طريقة الإنهاء،
 * بما فيها الإنهاء القسري من مدير المهام — بخلاف ملف علامة يُحذف يدوياً وقد يبقى
 * عالقاً بعد انهيار فيمنع التشغيل إلى الأبد.
 */
public final class SingleInstance {

    // تُحفظ كحقول ساكنة طوال عمر العملية: القفل يبقى ما بقيت القناة مفتوحة
    private static RandomAccessFile lockFileHandle;
    private static FileChannel channel;
    private static FileLock lock;

    /**
     * يحاول حجز القفل باسم التطبيق.
     *
     * @return true إن كانت هذه أول نسخة، وfalse إن كانت نسخة أخرى تعمل بالفعل
     */
    public static boolean acquire(String appName) {
        try {
            File lockFile = resolveLockFile(appName);
            lockFileHandle = new RandomAccessFile(lockFile, "rw");
            channel = lockFileHandle.getChannel();
            lock = channel.tryLock();
            if (lock == null) {
                release();
                return false;                    // عملية أخرى تمسك القفل
            }
            // تحرير مرتّب عند الإغلاق الطبيعي؛ النظام يتكفّل بالباقي
            Runtime.getRuntime().addShutdownHook(new Thread(SingleInstance::release));
            return true;
        } catch (OverlappingFileLockException e) {
            return false;                        // نفس الـ JVM يمسكه أصلاً
        } catch (Exception e) {
            // تعذّر إنشاء القفل (مجلد للقراءة فقط مثلاً): نسمح بالتشغيل بدل منعه
            Logger.getInstance().warning("تعذّر تفعيل حارس النسخة الواحدة: " + e.getMessage());
            return true;
        }
    }

    private static synchronized void release() {
        try {
            if (lock != null && lock.isValid()) lock.release();
        } catch (Exception ignored) { /* الإنهاء جارٍ، والنظام يحرّر القفل */ }
        try {
            if (channel != null && channel.isOpen()) channel.close();
        } catch (Exception ignored) { }
        try {
            if (lockFileHandle != null) lockFileHandle.close();
        } catch (Exception ignored) { }
        lock = null;
        channel = null;
        lockFileHandle = null;
    }

    /** ملف القفل بجانب قاعدة البيانات، لا في مجلد التثبيت غير القابل للكتابة. */
    private static File resolveLockFile(String appName) {
        String dir = System.getenv("APPDATA");
        if (dir == null || dir.trim().isEmpty()) {
            dir = System.getProperty("user.home");
        }
        File folder = new File(dir, "XrayClinic");
        if (!folder.exists() && !folder.mkdirs()) {
            folder = new File(System.getProperty("java.io.tmpdir"));
        }
        return new File(folder, appName + ".lock");
    }

    private SingleInstance() { }
}
