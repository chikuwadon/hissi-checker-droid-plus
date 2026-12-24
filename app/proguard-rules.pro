# HomeActivity.simpleName is a persistent preferences namespace.
-keepnames class com.chikuwadon.hissidroidplus.HomeActivity
# AndroidX reconstructs these types after configuration changes and process death.
-keep,allowoptimization class com.chikuwadon.hissidroidplus.** extends androidx.fragment.app.Fragment {
    public <init>();
}
-keep,allowoptimization class com.chikuwadon.hissidroidplus.** extends androidx.lifecycle.ViewModel {
    public <init>();
}
