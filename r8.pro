# Regras do R8 (encolhe e otimiza o classes.dex).
# A Activity e o widget sao citados pelo nome no AndroidManifest.xml: o nome e o construtor precisam ficar.
-keep class app.tarefas.Main { <init>(); }
-keep class app.tarefas.Widget { <init>(); }
-allowaccessmodification
-repackageclasses
