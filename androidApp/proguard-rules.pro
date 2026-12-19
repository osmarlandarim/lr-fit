# Regras do R8 para o build de release do LR-FIT.

# pdfbox-android: o decodificador de JPEG 2000 (com.gemalto.jp2) e opcional e nao e usado
# (a ficha so le texto do PDF). Sem esta linha o R8 para por classe ausente.
-dontwarn com.gemalto.jp2.**
