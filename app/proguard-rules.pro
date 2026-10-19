# The default Android rules cover most code. Each rule below says why it is needed.

# Credential Manager finds its Google Play services provider by reflection; without this,
# code shrinking removes it and "Continue with Google" fails in release builds only.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
