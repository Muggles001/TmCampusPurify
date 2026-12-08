package de.robv.android.xposed;

import java.lang.reflect.Member;

// 仅供编译；运行时由 LSPosed 提供实现，不打进 APK。
public abstract class XC_MethodHook {
    public XC_MethodHook() {
    }

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
    }

    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
    }

    public static class MethodHookParam {
        public Member method;
        public Object thisObject;
        public Object[] args;

        public Object getResult() {
            throw new UnsupportedOperationException();
        }

        public void setResult(Object result) {
            throw new UnsupportedOperationException();
        }
    }

    public class Unhook {
    }
}
