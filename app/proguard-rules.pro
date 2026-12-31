# Mammoth references javax.xml.stream only for its embedded-style-map writer,
# which is disabled in DocumentPreparer. Android has no StAX implementation.
-dontwarn javax.xml.stream.**
