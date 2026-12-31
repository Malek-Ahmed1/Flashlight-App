# R8 uses the Android SDK defaults and consumer rules from dependencies.

# PDFBox Android's optional JPEG-2000 codec is not bundled; ordinary PDF images remain supported.
-dontwarn com.gemalto.jp2.**
