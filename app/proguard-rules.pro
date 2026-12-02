# Reglas de ofuscación de Wenagastos.
# La app no usa reflexión propia. SQLCipher y Room traen sus reglas de consumidor: SQLCipher
# conserva su JNI (`net.zetetic.database.**`) y Room la subclase de `RoomDatabase`. Lo único que
# R8 no puede renombrar son los enums de la app: Room y las preferencias los guardan por su
# nombre, y renombrarlos dejaría ilegible lo escrito por una versión anterior.
-keepclassmembers enum cl.wenasea.wenagastos.** { *; }
