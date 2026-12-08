# kotlinx.serialization keeps its generated serializers through its own rules; Retrofit services are interfaces.
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, AnnotationDefault
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
# A @Serializable model that only appears as a Retrofit type argument (DataEnvelope<CompletedAttachment>,
# FeedPage<NoContext>) is never read in code: R8 dropped it, rewrote the method's signature to Object and Retrofit
# refused the method before sending (attachments never completed, profile/crowd posts and bookmarks failed). Keep them all.
-keep,allowobfuscation @kotlinx.serialization.Serializable class **
# libsodium binding (JNA)
-keep class com.sun.jna.** { *; }
-keep class com.goterl.lazysodium.** { *; }
-dontwarn java.awt.**
