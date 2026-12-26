# R8 9.5 narrows the type of this method's last parameter in some builds and not in others, depending on timing. F-Droid's
# rebuild could then differ from the release. Remove this with R8 9.6, which should have the fix.
-keepclassmembers,allowobfuscation,allowshrinking class kotlinx.coroutines.flow.FlowKt__LimitKt {
  *** *emitAbort*(...);
}
