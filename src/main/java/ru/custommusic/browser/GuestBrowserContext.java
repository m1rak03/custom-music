package ru.custommusic.browser;
/** Only the creating render thread uses this bridge; dedicated servers never load CEF types. */
public final class GuestBrowserContext {public static final ThreadLocal<Boolean> CREATING=ThreadLocal.withInitial(()->false);public static final ThreadLocal<Object> CREATED=new ThreadLocal<>();private GuestBrowserContext(){}}
