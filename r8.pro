# Regras do R8 (encolhe e otimiza o classes.dex).
# A Activity e citada pelo nome no AndroidManifest.xml: o nome e o construtor precisam ficar.
-keep class app.tarefas.Main { <init>(); }
-allowaccessmodification
-repackageclasses
