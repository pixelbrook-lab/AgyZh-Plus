package com.agy.zh.bubble;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import com.agy.zh.Log;

import java.io.File;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.libxposed.api.XposedModule;

/**
 * Antigravity 气泡内原生文件、文件夹与代码 Diff 叠层引擎（方案 A）。
 * <p>
 * 零硬编码混淆类名：通过 {@link DexSignatureResolver} 锚定公开类与 Kotlin data class 特征，
 * 在 {@code ConversationBubbleActivity} 的内容容器顶层按需叠放独立 {@code ComposeView} 页面栈，
 * 直接调用官方原生 {@code ConversationFiles}、{@code WorkspaceFile}（含右上角系统转发）与 {@code TurnDiff}，
 * 不修改聊天气泡的 Compose Slot Table；任何异常自动清理叠层并回退原版全屏打开行为。
 */
public final class BubbleInlinePagesHook {
    private static final String BUBBLE_ACT_CLASS =
            "com.google.android.apps.antigravity.mobile.ConversationBubbleActivity";
    private static final String COMPOSE_VIEW_CLASS =
            "androidx.compose.ui.platform.ComposeView";
    private static final String CACHE_FILE_NAME = "agyzh_plus_bubble_sigs_v2.properties";
    private static final int OVERLAY_CONTAINER_ID = 0x5A484255;

    private final AtomicBoolean installed = new AtomicBoolean(false);
    private final AtomicBoolean coreHooksInstalled = new AtomicBoolean(false);
    private final CountDownLatch resolveLatch = new CountDownLatch(1);
    private final AtomicInteger keySeed = new AtomicInteger(0x41475901);

    private volatile boolean inlineFilesEnabled = true;
    private volatile boolean inlineDiffEnabled = true;

    private volatile XposedModule module;
    private volatile ClassLoader appClassLoader;
    private volatile DexSignatureResolver.Resolved sig;

    // 运行时反射句柄
    private Class<?> bubbleActCls;
    private Constructor<?> composeViewCtor;
    private Method composeViewSetContent;
    private Constructor<?> composableLambdaCtor;
    private Method providerMethod;
    private Class<?> providedValueCls;
    private Field providedValueKeyField;
    private Method appThemeMethod;
    private Class<?> func0Cls;
    private Class<?> func1Cls;
    private Class<?> func2Cls;
    private Object modifierCompanion;
    private Object kotlinUnit;
    private Object noopFunc0;

    private Method convScreenMethod;
    private Method filesScreenMethod;
    private Method wsFileScreenMethod;
    private Object wsFileDefaultWakeEnum;
    private Method turnDiffScreenMethod;

    // 线程态与会话态
    private final ThreadLocal<BubbleSession> activeBubbleSession = new ThreadLocal<>();
    private final ThreadLocal<Integer> convScreenDepth = ThreadLocal.withInitial(() -> 0);
    private final ThreadLocal<Boolean> inOverlayThemeCall = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private volatile boolean hasCapturedTheme = false;
    private volatile boolean capturedThemeDark = false;
    private volatile int capturedThemeDefaultMask = 1;
    private final Map<Activity, BubbleSession> activitySessions =
            Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<Object, BubbleSession> origCallbackSessions =
            Collections.synchronizedMap(new WeakHashMap<>());
    private final ConcurrentHashMap<Object, Object> globalActivityProvidedValues =
            new ConcurrentHashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public void updateConfig(boolean inlineFiles, boolean inlineDiff) {
        this.inlineFilesEnabled = inlineFiles;
        this.inlineDiffEnabled = inlineDiff;
    }

    public void install(XposedModule xposedModule, ClassLoader cl, Application app) {
        if (xposedModule == null || cl == null || app == null) return;
        if (!installed.compareAndSet(false, true)) return;

        this.module = xposedModule;
        this.appClassLoader = cl;

        try {
            bubbleActCls = cl.loadClass(BUBBLE_ACT_CLASS);
        } catch (Throwable t) {
            Log.w("BubbleInline: 未找到 ConversationBubbleActivity，跳过挂载");
            resolveLatch.countDown();
            return;
        }

        // 优先挂轻量生命周期与返回键兜底钩子
        hookBubbleActivityLifecycle();

        List<String> apkPaths = collectApkPaths(app);
        long verCode = resolveVersionCode(app);
        File cacheFile = new File(app.getCacheDir(), CACHE_FILE_NAME);

        // 先尝试同步命中磁盘缓存（~1ms），无缓存则后台异步扫描不阻塞冷启动
        DexSignatureResolver.Resolved cached = readCacheOnly(cacheFile, verCode);
        if (cached != null && cached.isCoreReady()) {
            finishResolveAndHook(cached, "cache");
            return;
        }

        ExecutorService bg = Executors.newSingleThreadExecutor(r -> {
            Thread th = new Thread(r, "AgyZhPlus-DexResolver");
            th.setDaemon(true);
            return th;
        });
        bg.execute(() -> {
            try {
                long t0 = System.currentTimeMillis();
                DexSignatureResolver.Resolved resolved =
                        DexSignatureResolver.resolveWithCache(apkPaths, verCode, cacheFile);
                long dt = System.currentTimeMillis() - t0;
                if (resolved != null && resolved.isCoreReady()) {
                    Log.i("BubbleInline: DEX 特征解析完成（" + dt + " ms）" + resolved);
                    finishResolveAndHook(resolved, "scan");
                } else {
                    Log.w("BubbleInline: DEX 特征未完整命中（" + dt + " ms），保持原版全屏跳转");
                    resolveLatch.countDown();
                }
            } catch (Throwable t) {
                Log.e("BubbleInline: DEX 特征解析异常", t);
                resolveLatch.countDown();
            } finally {
                bg.shutdown();
            }
        });
    }

    private void finishResolveAndHook(DexSignatureResolver.Resolved resolved, String source) {
        try {
            this.sig = resolved;
            if (bindRuntimeHandles(resolved)) {
                installComposeHooks(resolved);
                Log.i("BubbleInline: 原生气泡叠层已就绪（source=" + source
                        + ", files=" + (filesScreenMethod != null)
                        + ", wsFile=" + (wsFileScreenMethod != null)
                        + ", diff=" + (turnDiffScreenMethod != null) + "）");
            }
        } catch (Throwable t) {
            Log.e("BubbleInline: 绑定运行时反射或安装 Hook 失败", t);
        } finally {
            resolveLatch.countDown();
        }
    }

    private void hookBubbleActivityLifecycle() {
        try {
            Method onCreate = bubbleActCls.getDeclaredMethod("onCreate", Bundle.class);
            onCreate.setAccessible(true);
            module.hook(onCreate).intercept(chain -> {
                // 若首次升级后立即打开气泡且后台扫描尚未结束，短等待确保 Hook 就绪
                if (resolveLatch.getCount() > 0) {
                    try {
                        resolveLatch.await(1500, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ignored) {}
                }
                Object self = chain.getThisObject();
                if (self instanceof Activity) {
                    getOrCreateSession((Activity) self);
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            Log.w("BubbleInline: hook onCreate 失败：" + t.getMessage());
        }

        try {
            Method onDestroy = bubbleActCls.getDeclaredMethod("onDestroy");
            onDestroy.setAccessible(true);
            module.hook(onDestroy).intercept(chain -> {
                Object self = chain.getThisObject();
                if (self instanceof Activity) {
                    BubbleSession s = activitySessions.remove(self);
                    if (s != null) s.cleanup();
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            Log.w("BubbleInline: hook onDestroy 失败：" + t.getMessage());
        }

        // 兜底处理物理/传统返回键
        try {
            Method dispatchKey = Activity.class.getDeclaredMethod("dispatchKeyEvent", KeyEvent.class);
            dispatchKey.setAccessible(true);
            module.hook(dispatchKey).intercept(chain -> {
                Object self = chain.getThisObject();
                if (self != null && bubbleActCls.isInstance(self)) {
                    Object arg0 = chain.getArg(0);
                    if (arg0 instanceof KeyEvent) {
                        KeyEvent ev = (KeyEvent) arg0;
                        if (ev.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                            BubbleSession s = activitySessions.get(self);
                            if (s != null && s.hasOverlays()) {
                                if (ev.getAction() == KeyEvent.ACTION_UP && !ev.isCanceled()) {
                                    s.popTop();
                                }
                                return Boolean.TRUE;
                            }
                        }
                    }
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            Log.w("BubbleInline: hook dispatchKeyEvent 失败：" + t.getMessage());
        }
    }

    private boolean bindRuntimeHandles(DexSignatureResolver.Resolved r) throws Exception {
        ClassLoader cl = this.appClassLoader;

        Class<?> composeViewCls = cl.loadClass(COMPOSE_VIEW_CLASS);
        composeViewCtor = composeViewCls.getConstructor(Context.class);
        composeViewCtor.setAccessible(true);

        func0Cls = cl.loadClass(r.func0Class);
        func2Cls = cl.loadClass(r.func2Class);
        if (r.func1Class != null) {
            func1Cls = cl.loadClass(r.func1Class);
        }

        for (Method m : composeViewCls.getDeclaredMethods()) {
            Class<?>[] pt = m.getParameterTypes();
            if (pt.length == 1 && pt[0] == func2Cls && m.getReturnType() == void.class) {
                m.setAccessible(true);
                composeViewSetContent = m;
                break;
            }
        }
        if (composeViewSetContent == null) {
            Log.w("BubbleInline: 未找到 ComposeView.setContent");
            return false;
        }

        Class<?> lambdaCls = cl.loadClass(r.composableLambdaClass);
        composableLambdaCtor = lambdaCls.getDeclaredConstructor(int.class, boolean.class, Object.class);
        composableLambdaCtor.setAccessible(true);

        Class<?> composerCls = cl.loadClass(r.composerClass);
        providedValueCls = cl.loadClass(r.providedValueClass);
        Class<?> providedArrCls = Array.newInstance(providedValueCls, 0).getClass();
        Class<?> providerCls = cl.loadClass(r.providerClass);
        providerMethod = providerCls.getDeclaredMethod(
                r.providerMethod, providedArrCls, func2Cls, composerCls, int.class);
        providerMethod.setAccessible(true);
        providedValueKeyField = findProvidedValueKeyField(providedValueCls);

        Class<?> themeCls = cl.loadClass(r.appThemeClass);
        appThemeMethod = themeCls.getDeclaredMethod(
                r.appThemeMethod, boolean.class, func2Cls, composerCls, int.class, int.class);
        appThemeMethod.setAccessible(true);

        // Kotlin Unit 单例
        if (r.unitClass != null && r.unitField != null) {
            Class<?> unitCls = cl.loadClass(r.unitClass);
            Field uf = unitCls.getDeclaredField(r.unitField);
            uf.setAccessible(true);
            kotlinUnit = uf.get(null);
        }

        // Modifier.Companion
        if (r.modifierClass != null) {
            Class<?> modCls = cl.loadClass(r.modifierClass);
            for (Field f : modCls.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) && modCls.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    Object v = f.get(null);
                    if (v != null) {
                        modifierCompanion = v;
                        break;
                    }
                }
            }
        }

        noopFunc0 = makeFunc0(() -> {});

        convScreenMethod = findMethodByNameAndCount(
                cl.loadClass(r.convScreenClass), r.convScreenMethod, r.convScreenParamCount);
        if (convScreenMethod == null) {
            Log.w("BubbleInline: 未找到 ConversationScreen 方法");
            return false;
        }

        if (r.hasFilesScreen()) {
            filesScreenMethod = findMethodByNameAndCount(
                    cl.loadClass(r.filesScreenClass), r.filesScreenMethod, r.filesScreenParamCount);
        }

        if (r.hasWsFileScreen()) {
            wsFileScreenMethod = findMethodByNameAndCount(
                    cl.loadClass(r.wsFileScreenClass), r.wsFileScreenMethod, r.wsFileScreenParamCount);
            Class<?> enumCls = cl.loadClass(r.wsFileWakeEnumClass);
            Object[] constants = enumCls.getEnumConstants();
            if (constants != null && constants.length > 0) {
                wsFileDefaultWakeEnum = constants[0];
            }
        }

        if (r.hasTurnDiffScreen()) {
            turnDiffScreenMethod = findMethodByNameAndCount(
                    cl.loadClass(r.turnDiffScreenClass), r.turnDiffScreenMethod, r.turnDiffScreenParamCount);
        }

        return filesScreenMethod != null || wsFileScreenMethod != null;
    }

    private void installComposeHooks(DexSignatureResolver.Resolved r) throws Exception {
        if (!coreHooksInstalled.compareAndSet(false, true)) return;

        // 1. Hook ConversationBubbleActivity.<bubbleContentMethod>(String, String, String, AccountScope, Composer, int)
        Method bubbleContent = findMethodByNameAndCount(bubbleActCls, r.bubbleContentMethod, 6);
        if (bubbleContent == null) {
            throw new IllegalStateException("未找到气泡 6 参渲染入口: " + r.bubbleContentMethod);
        }
        module.hook(bubbleContent).intercept(chain -> {
            Object self = chain.getThisObject();
            BubbleSession prev = activeBubbleSession.get();
            BubbleSession cur = (self instanceof Activity) ? getOrCreateSession((Activity) self) : null;
            if (cur != null) {
                activeBubbleSession.set(cur);
            }
            try {
                return chain.proceed();
            } finally {
                if (prev != null) activeBubbleSession.set(prev);
                else activeBubbleSession.remove();
            }
        });

        // 1.5 Hook AppTheme(boolean darkTheme, Function2, Composer, int changed, int defaultMask)
        // 精确同步 Antigravity 应用内手动锁定的深/浅色模式与系统跟随模式
        try {
            module.hook(appThemeMethod).intercept(chain -> {
                if (!Boolean.TRUE.equals(inOverlayThemeCall.get())) {
                    try {
                        Object a0 = chain.getArg(0);
                        Object a4 = chain.getArg(4);
                        if (a0 instanceof Boolean && a4 instanceof Integer) {
                            capturedThemeDark = (Boolean) a0;
                            capturedThemeDefaultMask = (Integer) a4;
                            hasCapturedTheme = true;
                        }
                    } catch (Throwable ignored) {}
                }
                return chain.proceed();
            });
        } catch (Throwable t) {
            Log.w("BubbleInline: hook AppTheme 失败（将使用默认跟随系统主题）：" + t.getMessage());
        }

        // 2. Hook CompositionLocalProvider([ProvidedValue, Function2, Composer, int) 收集页面级上下文
        module.hook(providerMethod).intercept(chain -> {
            try {
                int inConv = convScreenDepth.get();
                if (inConv == 0) {
                    Object arr = chain.getArg(0);
                    if (arr != null && arr.getClass().isArray()) {
                        int len = Array.getLength(arr);
                        BubbleSession cur = activeBubbleSession.get();
                        if (cur != null) {
                            // 气泡 6 参方法内部提供的会话级 CompositionLocal（ViewModelStoreOwner、AccountScope、Llpi、Lkfd）
                            for (int i = 0; i < len; i++) {
                                Object pv = Array.get(arr, i);
                                if (pv != null) cur.recordProvidedValue(pv, extractProvidedKey(pv));
                            }
                        } else if (len >= 5) {
                            // Activity 顶层服务级 CompositionLocal（如 TailwindRuntime、BrandLabel、FeedbackLauncher 等）
                            for (int i = 0; i < len; i++) {
                                Object pv = Array.get(arr, i);
                                if (pv != null) {
                                    globalActivityProvidedValues.put(extractProvidedKey(pv), pv);
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
            return chain.proceed();
        });

        // 3. Hook ConversationScreen，仅在气泡上下文内替换文件 / HTML源码 / 文件夹 / TurnDiff 回调
        module.hook(convScreenMethod).intercept(chain -> {
            BubbleSession session = activeBubbleSession.get();
            int depth = convScreenDepth.get();
            convScreenDepth.set(depth + 1);
            try {
                List<Object> argList = chain.getArgs();
                if (argList == null || argList.size() < 6) {
                    return chain.proceed();
                }
                Object[] args = argList.toArray(new Object[0]);
                // 若 Compose 局部重组跳过外层直接重进 ConversationScreen，通过原版回调对象反查所属气泡会话
                if (session == null) {
                    session = resolveSessionFromCallbacks(args[2], args[4], args[5]);
                }
                if (session == null) {
                    return chain.proceed();
                }
                String convId = (args[0] instanceof String) ? (String) args[0] : null;
                if (convId == null || convId.isEmpty()) {
                    return chain.proceed();
                }

                Object reviewVm = null;
                int revIdx = sig != null ? sig.convScreenReviewVmIdx : -1;
                if (revIdx >= 0 && revIdx < args.length) {
                    reviewVm = args[revIdx];
                }
                session.updateConversationState(convId, reviewVm, args[2], args[3], args[4], args[5]);
                rememberCallbackSession(session, args[2], args[3], args[4], args[5]);

                boolean modified = false;
                if (inlineFilesEnabled) {
                    if (wsFileScreenMethod != null && wsFileDefaultWakeEnum != null) {
                        args[2] = session.proxyOpenFile;
                        args[3] = session.proxyOpenHtmlSource;
                        modified = true;
                    }
                    if (filesScreenMethod != null) {
                        args[4] = session.proxyOpenFilesFolder;
                        modified = true;
                    }
                }
                if (inlineDiffEnabled && turnDiffScreenMethod != null && modifierCompanion != null && func1Cls != null) {
                    args[5] = session.proxyOpenTurnDiff;
                    modified = true;
                }
                return modified ? chain.proceed(args) : chain.proceed();
            } finally {
                if (depth <= 0) convScreenDepth.remove();
                else convScreenDepth.set(depth);
            }
        });
    }

    private void rememberCallbackSession(BubbleSession session, Object... callbacks) {
        if (session == null || callbacks == null) return;
        for (Object cb : callbacks) {
            if (cb != null && !Proxy.isProxyClass(cb.getClass())) {
                origCallbackSessions.put(cb, session);
            }
        }
    }

    private BubbleSession resolveSessionFromCallbacks(Object... callbacks) {
        if (callbacks == null) return null;
        for (Object cb : callbacks) {
            if (cb == null) continue;
            BubbleSession cached = origCallbackSessions.get(cb);
            if (cached != null) return cached;
            // 二级反查：扫描 lambda 字段是否直接捕获了 ConversationBubbleActivity 实例
            try {
                for (Field f : cb.getClass().getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    Object v = f.get(cb);
                    if (v != null && bubbleActCls.isInstance(v)) {
                        BubbleSession s = getOrCreateSession((Activity) v);
                        origCallbackSessions.put(cb, s);
                        return s;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private BubbleSession getOrCreateSession(Activity act) {
        synchronized (activitySessions) {
            BubbleSession s = activitySessions.get(act);
            if (s == null) {
                s = new BubbleSession(act);
                activitySessions.put(act, s);
            }
            return s;
        }
    }

    private Object extractProvidedKey(Object pv) {
        if (providedValueKeyField != null) {
            try {
                Object k = providedValueKeyField.get(pv);
                if (k != null) return k;
            } catch (Throwable ignored) {}
        }
        return System.identityHashCode(pv);
    }

    private static Field findProvidedValueKeyField(Class<?> pvCls) {
        for (Field f : pvCls.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            Class<?> t = f.getType();
            if (!t.isPrimitive() && t != Object.class && !t.getName().startsWith("java.")) {
                f.setAccessible(true);
                return f;
            }
        }
        return null;
    }

    private Object makeFunc0(Runnable action) {
        return Proxy.newProxyInstance(appClassLoader, new Class<?>[]{func0Cls},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                    if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
                    if ("toString".equals(name)) return "AgyZhPlusFunc0";
                    action.run();
                    return kotlinUnit;
                });
    }

    private Object makeFunc1Int(IntConsumer action) {
        return Proxy.newProxyInstance(appClassLoader, new Class<?>[]{func1Cls},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                    if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
                    if ("toString".equals(name)) return "AgyZhPlusFunc1";
                    int val = 0;
                    if (args != null && args.length >= 1 && args[0] instanceof Number) {
                        val = ((Number) args[0]).intValue();
                    }
                    action.accept(val);
                    return kotlinUnit;
                });
    }

    private Object makeFunc2String(BiStringConsumer action) {
        return Proxy.newProxyInstance(appClassLoader, new Class<?>[]{func2Cls},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                    if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
                    if ("toString".equals(name)) return "AgyZhPlusFunc2";
                    String a0 = (args != null && args.length >= 1 && args[0] != null) ? String.valueOf(args[0]) : "";
                    String a1 = (args != null && args.length >= 2 && args[1] != null) ? String.valueOf(args[1]) : "";
                    action.accept(a0, a1);
                    return kotlinUnit;
                });
    }

    private Object makeComposableLambda(ComposableBody body) throws Exception {
        int key = keySeed.getAndIncrement();
        InvocationHandler h = (proxy, method, args) -> {
            String name = method.getName();
            if ("hashCode".equals(name)) return System.identityHashCode(proxy);
            if ("equals".equals(name)) return args != null && args.length == 1 && proxy == args[0];
            if ("toString".equals(name)) return "AgyZhPlusComposable#" + key;
            if (args != null && args.length >= 2) {
                Object composer = args[0];
                int changed = (args[1] instanceof Number) ? ((Number) args[1]).intValue() : 0;
                body.compose(composer, changed);
            }
            return kotlinUnit;
        };
        Object fn2 = Proxy.newProxyInstance(appClassLoader, new Class<?>[]{func2Cls}, h);
        return composableLambdaCtor.newInstance(key, true, fn2);
    }

    private static void invokeOriginalCallback(Object callback, Object... callArgs) {
        if (callback == null) return;
        try {
            int arity = callArgs != null ? callArgs.length : 0;
            for (Method m : callback.getClass().getMethods()) {
                if (m.getDeclaringClass() == Object.class) continue;
                if (m.getParameterCount() == arity) {
                    m.setAccessible(true);
                    m.invoke(callback, callArgs);
                    return;
                }
            }
        } catch (Throwable t) {
            Log.w("BubbleInline: 回退调用原版回调失败：" + t.getMessage());
        }
    }

    private static Method findMethodByNameAndCount(Class<?> cls, String name, int paramCount) {
        if (cls == null || name == null) return null;
        for (Method m : cls.getDeclaredMethods()) {
            if (name.equals(m.getName()) && m.getParameterCount() == paramCount) {
                m.setAccessible(true);
                return m;
            }
        }
        return null;
    }

    private static DexSignatureResolver.Resolved readCacheOnly(File cacheFile, long verCode) {
        if (cacheFile == null || !cacheFile.isFile()) return null;
        try (java.io.FileInputStream fis = new java.io.FileInputStream(cacheFile)) {
            java.util.Properties p = new java.util.Properties();
            p.load(fis);
            return DexSignatureResolver.Resolved.fromProperties(p, verCode);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static List<String> collectApkPaths(Application app) {
        List<String> paths = new ArrayList<>();
        try {
            ApplicationInfo ai = app.getApplicationInfo();
            if (ai.sourceDir != null) paths.add(ai.sourceDir);
            if (ai.splitSourceDirs != null) {
                for (String s : ai.splitSourceDirs) {
                    if (s != null) paths.add(s);
                }
            }
        } catch (Throwable ignored) {}
        return paths;
    }

    @SuppressWarnings("deprecation")
    private static long resolveVersionCode(Application app) {
        try {
            PackageInfo pi = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private interface BiStringConsumer {
        void accept(String a, String b);
    }

    private interface ComposableBody {
        void compose(Object composer, int changed) throws Throwable;
    }

    // ==================== 单气泡会话与独立 ComposeView 叠层栈 ====================

    private final class BubbleSession {
        final WeakReference<Activity> activityRef;
        final Map<Object, Object> bubbleProvidedValues = new LinkedHashMap<>();
        final Deque<View> overlayStack = new ArrayDeque<>();

        volatile String conversationId;
        volatile Object reviewVm;
        volatile Object origOnOpenFile;
        volatile Object origOnOpenHtmlSource;
        volatile Object origOnOpenFilesFolder;
        volatile Object origOnOpenTurnDiff;

        // 复用稳定代理实例，避免 ConversationScreen 每次重组都因 lambda 变化触发多余重组
        final Object proxyOpenFile;
        final Object proxyOpenHtmlSource;
        final Object proxyOpenFilesFolder;
        final Object proxyOpenTurnDiff;

        private FrameLayout overlayContainer;
        private Object backCallbackObj;
        private boolean backCallbackRegistered = false;
        private long lastPushTimeMs = 0L;
        private String lastPushTag = null;

        BubbleSession(Activity activity) {
            this.activityRef = new WeakReference<>(activity);
            this.proxyOpenFile = makeFunc2String((path, title) ->
                    mainHandler.post(() -> handleOpenFile(path, title, false)));
            this.proxyOpenHtmlSource = makeFunc2String((path, title) ->
                    mainHandler.post(() -> handleOpenFile(path, title, true)));
            this.proxyOpenFilesFolder = makeFunc0(() ->
                    mainHandler.post(this::handleOpenFilesFolder));
            this.proxyOpenTurnDiff = func1Cls != null
                    ? makeFunc1Int(stepIdx -> mainHandler.post(() -> handleOpenTurnDiff(stepIdx)))
                    : null;
        }

        synchronized void recordProvidedValue(Object pv, Object key) {
            bubbleProvidedValues.put(key, pv);
        }

        void updateConversationState(String convId, Object revVm,
                                     Object origFile, Object origHtml, Object origFolder, Object origDiff) {
            this.conversationId = convId;
            if (revVm != null) this.reviewVm = revVm;
            this.origOnOpenFile = origFile;
            this.origOnOpenHtmlSource = origHtml;
            this.origOnOpenFilesFolder = origFolder;
            this.origOnOpenTurnDiff = origDiff;
        }

        boolean hasOverlays() {
            return !overlayStack.isEmpty();
        }

        private Object buildProvidedArray(Map<Object, Object> source) {
            Object arr = Array.newInstance(providedValueCls, source.size());
            int idx = 0;
            for (Object pv : source.values()) {
                Array.set(arr, idx++, pv);
            }
            return arr;
        }

        private Object buildBubbleProvidedArray() {
            synchronized (this) {
                return buildProvidedArray(bubbleProvidedValues);
            }
        }

        private Object buildGlobalProvidedArray() {
            return buildProvidedArray(new LinkedHashMap<>(globalActivityProvidedValues));
        }

        private void handleOpenFilesFolder() {
            if (!inlineFilesEnabled || filesScreenMethod == null) {
                invokeOriginalCallback(origOnOpenFilesFolder);
                return;
            }
            String convId = this.conversationId;
            if (convId == null || convId.isEmpty()) {
                invokeOriginalCallback(origOnOpenFilesFolder);
                return;
            }
            Object onBack = makeFunc0(() -> mainHandler.post(this::popTop));
            Object onOpenFile = makeFunc2String((path, title) ->
                    mainHandler.post(() -> handleOpenFile(path, title, false)));
            boolean ok = pushOverlay("ConversationFiles", (composer, changed) -> {
                filesScreenMethod.invoke(null, convId, onOpenFile, onBack, null, null, null, composer, 0);
            }, () -> invokeOriginalCallback(origOnOpenFilesFolder));
            if (!ok) {
                invokeOriginalCallback(origOnOpenFilesFolder);
            }
        }

        private void handleOpenFile(String path, String title, boolean htmlPrefersSource) {
            Object fallback = htmlPrefersSource ? origOnOpenHtmlSource : origOnOpenFile;
            if (!inlineFilesEnabled || wsFileScreenMethod == null || wsFileDefaultWakeEnum == null) {
                invokeOriginalCallback(fallback, path, title);
                return;
            }
            String convId = this.conversationId;
            if (convId == null || convId.isEmpty() || path == null || path.isEmpty()) {
                invokeOriginalCallback(fallback, path, title);
                return;
            }
            final DexSignatureResolver.Resolved r = sig;
            if (r == null || !r.hasWsFileScreen()) {
                invokeOriginalCallback(fallback, path, title);
                return;
            }
            final String safeTitle = (title != null && !title.isEmpty()) ? title : extractFileName(path);
            final Object onBack = makeFunc0(() -> mainHandler.post(this::popTop));
            final Object onLinkedFile = makeFunc2String((linkedPath, linkedTitle) ->
                    mainHandler.post(() -> handleOpenFile(linkedPath, linkedTitle, false)));
            final Object capturedReviewVm = this.reviewVm;

            boolean ok = pushOverlay("WorkspaceFile:" + safeTitle, (composer, changed) -> {
                Object[] invokeArgs = new Object[r.wsFileScreenParamCount];
                invokeArgs[0] = convId;
                invokeArgs[1] = path;
                invokeArgs[2] = onBack;
                invokeArgs[3] = onLinkedFile;
                invokeArgs[4] = htmlPrefersSource;
                invokeArgs[5] = null; // Modifier
                if (r.wsFileTitleIdx >= 0 && r.wsFileTitleIdx < invokeArgs.length) {
                    invokeArgs[r.wsFileTitleIdx] = safeTitle;
                }
                if (r.wsFileWakeEnumIdx >= 0 && r.wsFileWakeEnumIdx < invokeArgs.length) {
                    invokeArgs[r.wsFileWakeEnumIdx] = wsFileDefaultWakeEnum;
                }
                if (r.wsFileReviewVmIdx >= 0 && r.wsFileReviewVmIdx < invokeArgs.length) {
                    invokeArgs[r.wsFileReviewVmIdx] = capturedReviewVm;
                }
                if (r.wsFileTailCallbackIdx >= 0 && r.wsFileTailCallbackIdx < invokeArgs.length) {
                    invokeArgs[r.wsFileTailCallbackIdx] = noopFunc0;
                }
                invokeArgs[r.wsFileComposerIdx] = composer;
                for (int k = r.wsFileComposerIdx + 1; k < invokeArgs.length; k++) {
                    invokeArgs[k] = 0;
                }
                wsFileScreenMethod.invoke(null, invokeArgs);
            }, () -> invokeOriginalCallback(fallback, path, title));
            if (!ok) {
                invokeOriginalCallback(fallback, path, title);
            }
        }

        private void handleOpenTurnDiff(int stepIndex) {
            if (!inlineDiffEnabled || turnDiffScreenMethod == null || modifierCompanion == null) {
                invokeOriginalCallback(origOnOpenTurnDiff, stepIndex);
                return;
            }
            String convId = this.conversationId;
            if (convId == null || convId.isEmpty()) {
                invokeOriginalCallback(origOnOpenTurnDiff, stepIndex);
                return;
            }
            Object onBack = makeFunc0(() -> mainHandler.post(this::popTop));
            Object onOpenFile = makeFunc2String((path, title) ->
                    mainHandler.post(() -> handleOpenFile(path, title, false)));
            boolean ok = pushOverlay("TurnDiff#" + stepIndex, (composer, changed) -> {
                turnDiffScreenMethod.invoke(
                        null, convId, stepIndex, onBack, onOpenFile, modifierCompanion, composer, 24576);
            }, () -> invokeOriginalCallback(origOnOpenTurnDiff, stepIndex));
            if (!ok) {
                invokeOriginalCallback(origOnOpenTurnDiff, stepIndex);
            }
        }

        private boolean pushOverlay(String pageTag, ComposableBody screenBody, Runnable onRenderErrorFallback) {
            Activity act = activityRef.get();
            if (act == null || act.isFinishing() || act.isDestroyed()) return false;
            long now = android.os.SystemClock.uptimeMillis();
            if (pageTag != null && pageTag.equals(lastPushTag) && (now - lastPushTimeMs) < 350L) {
                return true;
            }
            try {
                FrameLayout container = ensureContainer(act);
                if (container == null) return false;

                final Object globalArr = buildGlobalProvidedArray();
                final Object bubbleArr = buildBubbleProvidedArray();
                final int globalCount = Array.getLength(globalArr);
                final int bubbleCount = Array.getLength(bubbleArr);
                final AtomicBoolean failedOnce = new AtomicBoolean(false);
                final View[] viewHolder = new View[1];

                Object screenLambda = makeComposableLambda((composer, changed) -> {
                    try {
                        screenBody.compose(composer, changed);
                    } catch (Throwable t) {
                        Log.e("BubbleInline: 原生页渲染异常（" + pageTag + "），自动回退全屏", t);
                        if (failedOnce.compareAndSet(false, true)) {
                            mainHandler.post(() -> {
                                removeSpecificOverlay(viewHolder[0]);
                                if (onRenderErrorFallback != null) onRenderErrorFallback.run();
                            });
                        }
                    }
                });

                // 分层嵌套：globalActivityProvidedValues 放在 AppTheme 外层，防止旧深浅色 ColorScheme 污染新主题；
                // bubbleProvidedValues（气泡专属 ViewModelStoreOwner/AccountScope/Llpi/Lkfd）放在 AppTheme 内层。
                Object innerBody = (bubbleCount > 0)
                        ? makeComposableLambda((composer, changed) ->
                                providerMethod.invoke(null, bubbleArr, screenLambda, composer, 56))
                        : screenLambda;

                final boolean useDarkArg = hasCapturedTheme && capturedThemeDark;
                final int useMaskArg = hasCapturedTheme ? capturedThemeDefaultMask : 1;

                Object themedLambda = makeComposableLambda((composer, changed) -> {
                    inOverlayThemeCall.set(Boolean.TRUE);
                    try {
                        appThemeMethod.invoke(null, useDarkArg, innerBody, composer, 48, useMaskArg);
                    } finally {
                        inOverlayThemeCall.remove();
                    }
                });

                Object rootLambda = (globalCount > 0)
                        ? makeComposableLambda((composer, changed) ->
                                providerMethod.invoke(null, globalArr, themedLambda, composer, 56))
                        : themedLambda;

                View composeView = (View) composeViewCtor.newInstance(act);
                composeView.setClickable(true);
                composeView.setFocusable(true);
                int surfaceColor = resolveSurfaceBgColor(act, hasCapturedTheme, useDarkArg, useMaskArg);
                composeView.setBackgroundColor(surfaceColor);
                container.setBackgroundColor(surfaceColor);
                viewHolder[0] = composeView;

                composeViewSetContent.invoke(composeView, rootLambda);

                container.setVisibility(View.VISIBLE);
                container.addView(composeView, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                container.bringToFront();
                dispatchRootInsetsToChild(act, composeView);
                composeView.post(() -> dispatchRootInsetsToChild(act, composeView));
                composeView.postDelayed(() -> dispatchRootInsetsToChild(act, composeView), 120L);
                overlayStack.push(composeView);
                lastPushTag = pageTag;
                lastPushTimeMs = now;
                syncBackCallbackRegistration(act);
                Log.i("BubbleInline: 已在气泡内原地打开 " + pageTag
                        + "（depth=" + overlayStack.size()
                        + ", bubbleLocals=" + bubbleCount
                        + ", globalLocals=" + globalCount + "）");
                return true;
            } catch (Throwable t) {
                Log.e("BubbleInline: 构建叠层失败（" + pageTag + "），回退全屏", t);
                return false;
            }
        }

        private FrameLayout ensureContainer(Activity act) {
            if (overlayContainer != null && overlayContainer.getParent() != null) {
                return overlayContainer;
            }
            ViewGroup contentRoot = act.findViewById(android.R.id.content);
            if (contentRoot == null) return null;
            View existing = contentRoot.findViewById(OVERLAY_CONTAINER_ID);
            if (existing instanceof FrameLayout) {
                overlayContainer = (FrameLayout) existing;
                return overlayContainer;
            }
            FrameLayout fl = new FrameLayout(act);
            fl.setId(OVERLAY_CONTAINER_ID);
            fl.setClickable(true);
            fl.setFocusable(true);
            fl.setVisibility(View.GONE);
            fl.setElevation(64f);
            fl.setOnApplyWindowInsetsListener((v, insets) -> {
                View decor = act.getWindow() != null ? act.getWindow().getDecorView() : null;
                WindowInsets src = (decor != null && decor.getRootWindowInsets() != null)
                        ? new WindowInsets(decor.getRootWindowInsets())
                        : insets;
                ViewGroup vg = (ViewGroup) v;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    vg.getChildAt(i).dispatchApplyWindowInsets(new WindowInsets(src));
                }
                return insets;
            });
            contentRoot.addView(fl, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            overlayContainer = fl;
            return fl;
        }

        private void dispatchRootInsetsToChild(Activity act, View child) {
            if (act == null || child == null || !child.isAttachedToWindow()) return;
            try {
                View decor = act.getWindow() != null ? act.getWindow().getDecorView() : null;
                WindowInsets root = decor != null ? decor.getRootWindowInsets() : null;
                if (root != null) {
                    child.dispatchApplyWindowInsets(new WindowInsets(root));
                } else {
                    child.requestApplyInsets();
                }
            } catch (Throwable ignored) {}
        }

        void popTop() {
            if (overlayStack.isEmpty()) return;
            View top = overlayStack.pop();
            if (overlayContainer != null) {
                overlayContainer.removeView(top);
                if (overlayStack.isEmpty()) {
                    overlayContainer.setVisibility(View.GONE);
                }
            }
            Activity act = activityRef.get();
            if (act != null) syncBackCallbackRegistration(act);
            Log.i("BubbleInline: 气泡叠层已返回上一层（剩余 depth=" + overlayStack.size() + "）");
        }

        private void removeSpecificOverlay(View target) {
            if (target == null) return;
            overlayStack.remove(target);
            if (overlayContainer != null) {
                overlayContainer.removeView(target);
                if (overlayStack.isEmpty()) {
                    overlayContainer.setVisibility(View.GONE);
                }
            }
            Activity act = activityRef.get();
            if (act != null) syncBackCallbackRegistration(act);
        }

        private void syncBackCallbackRegistration(Activity act) {
            if (Build.VERSION.SDK_INT < 33) return;
            try {
                OnBackInvokedDispatcher dispatcher = act.getOnBackInvokedDispatcher();
                if (dispatcher == null) return;
                if (!overlayStack.isEmpty()) {
                    if (!backCallbackRegistered) {
                        if (backCallbackObj == null) {
                            backCallbackObj = (OnBackInvokedCallback) () -> mainHandler.post(this::popTop);
                        }
                        dispatcher.registerOnBackInvokedCallback(
                                OnBackInvokedDispatcher.PRIORITY_OVERLAY,
                                (OnBackInvokedCallback) backCallbackObj);
                        backCallbackRegistered = true;
                    }
                } else if (backCallbackRegistered && backCallbackObj != null) {
                    dispatcher.unregisterOnBackInvokedCallback((OnBackInvokedCallback) backCallbackObj);
                    backCallbackRegistered = false;
                }
            } catch (Throwable ignored) {}
        }

        void cleanup() {
            try {
                Activity act = activityRef.get();
                if (act != null && Build.VERSION.SDK_INT >= 33 && backCallbackRegistered && backCallbackObj != null) {
                    OnBackInvokedDispatcher dispatcher = act.getOnBackInvokedDispatcher();
                    if (dispatcher != null) {
                        dispatcher.unregisterOnBackInvokedCallback((OnBackInvokedCallback) backCallbackObj);
                    }
                }
            } catch (Throwable ignored) {}
            backCallbackRegistered = false;
            overlayStack.clear();
            if (overlayContainer != null) {
                try { overlayContainer.removeAllViews(); } catch (Throwable ignored) {}
                overlayContainer = null;
            }
            synchronized (this) {
                bubbleProvidedValues.clear();
            }
        }
    }

    private static int resolveSurfaceBgColor(Context ctx, boolean hasCaptured, boolean capturedDark, int defaultMask) {
        boolean isDark;
        if (hasCaptured && (defaultMask & 1) == 0) {
            isDark = capturedDark;
        } else {
            int uiMode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            isDark = (uiMode == Configuration.UI_MODE_NIGHT_YES);
        }
        return isDark ? 0xFF131314 : 0xFFFFFFFF;
    }

    private static String extractFileName(String path) {
        int idx = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return (idx >= 0 && idx + 1 < path.length()) ? path.substring(idx + 1) : path;
    }
}
