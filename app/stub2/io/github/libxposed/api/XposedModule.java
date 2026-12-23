package io.github.libxposed.api;

/** 模块入口基类：框架实例化后调用 attachFramework，再触发 onModuleLoaded。 */
public abstract class XposedModule extends XposedInterfaceWrapper implements XposedModuleInterface {}
