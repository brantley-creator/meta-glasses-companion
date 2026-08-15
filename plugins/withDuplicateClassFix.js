const { withGradleProperties, withAppBuildGradle } = require('@expo/config-plugins');

const STRIP_TASK_GROOVY = `
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

afterEvaluate {
    task stripMetaSdkDuplicates {
        description = "Strip duplicate com.facebook.* classes from Meta SDK fat AARs"
        doLast {
            def conflictPrefixes = [
                "com/facebook/jni/",
                "com/facebook/proguard/",
                "com/facebook/soloader/",
                "com/facebook/yoga/",
            ]

            def targetGroupPrefix = "com.meta.wearable"
            def found = false

            def strippedFiles = [] as Set

            rootProject.allprojects.each { proj ->
                proj.configurations.findAll { it.canBeResolved }.each { config ->
                    try {
                        config.resolvedConfiguration.resolvedArtifacts.each { artifact ->
                            if (!artifact.moduleVersion.id.group.startsWith(targetGroupPrefix)) return
                            if (!artifact.file.name.endsWith(".aar")) return
                            def aarFile = artifact.file

                            if (strippedFiles.contains(aarFile.absolutePath)) return
                            strippedFiles.add(aarFile.absolutePath)
                            found = true

                            def artifactId = artifact.moduleVersion.id.name
                            def artifactVersion = artifact.moduleVersion.id.version
                            println "Stripping duplicate Facebook classes from: \${artifactId}:\${artifactVersion} (\${aarFile})"

                            def tempDir = new File(buildDir, "meta-sdk-strip/\${artifactId}-\${artifactVersion}")
                            if (tempDir.exists()) {
                                tempDir.deleteDir()
                            }
                            tempDir.mkdirs()

                            def extractedAarDir = new File(tempDir, "aar-contents")
                            extractedAarDir.mkdirs()

                            def aarZip = new ZipFile(aarFile)
                            def classesJarFile = null
                            aarZip.entries().each { entry ->
                                def outFile = new File(extractedAarDir, entry.name)
                                if (entry.isDirectory()) {
                                    outFile.mkdirs()
                                } else {
                                    outFile.parentFile.mkdirs()
                                    outFile.bytes = aarZip.getInputStream(entry).bytes
                                    if (entry.name == "classes.jar") {
                                        classesJarFile = outFile
                                    }
                                }
                            }
                            aarZip.close()

                            if (classesJarFile == null || !classesJarFile.exists()) {
                                println "  No classes.jar found in \${artifactId}, skipping"
                                return
                            }

                            def classesDir = new File(tempDir, "classes-extracted")
                            classesDir.mkdirs()
                            def classesJarZip = new ZipFile(classesJarFile)
                            def strippedCount = 0

                            classesJarZip.entries().each { entry ->
                                def shouldStrip = conflictPrefixes.any { prefix -> entry.name.startsWith(prefix) }
                                if (shouldStrip) {
                                    strippedCount++
                                } else {
                                    def outFile = new File(classesDir, entry.name)
                                    if (entry.isDirectory()) {
                                        outFile.mkdirs()
                                    } else {
                                        outFile.parentFile.mkdirs()
                                        outFile.bytes = classesJarZip.getInputStream(entry).bytes
                                    }
                                }
                            }
                            classesJarZip.close()

                            println "  Stripped \${strippedCount} conflicting class entries from \${artifactId}"

                            if (strippedCount == 0) {
                                println "  No conflicts found, skipping repack"
                                return
                            }

                            def newClassesJar = new File(tempDir, "classes-stripped.jar")
                            def jarOut = new ZipOutputStream(new FileOutputStream(newClassesJar))
                            classesDir.eachFileRecurse { file ->
                                if (file.isFile()) {
                                    def relativePath = classesDir.toPath().relativize(file.toPath()).toString().replace('\\\\', '/')
                                    jarOut.putNextEntry(new ZipEntry(relativePath))
                                    jarOut.write(file.bytes)
                                    jarOut.closeEntry()
                                }
                            }
                            jarOut.close()

                            classesJarFile.bytes = newClassesJar.bytes

                            def newAarFile = new File(tempDir, "stripped.aar")
                            def aarOut = new ZipOutputStream(new FileOutputStream(newAarFile))
                            extractedAarDir.eachFileRecurse { file ->
                                if (file.isFile()) {
                                    def relativePath = extractedAarDir.toPath().relativize(file.toPath()).toString().replace('\\\\', '/')
                                    aarOut.putNextEntry(new ZipEntry(relativePath))
                                    aarOut.write(file.bytes)
                                    aarOut.closeEntry()
                                }
                            }
                            aarOut.close()

                            aarFile.bytes = newAarFile.bytes
                            println "  Successfully replaced \${aarFile.name} with stripped version"

                            tempDir.deleteDir()
                        }
                    } catch (Exception e) {
                        // Skip configurations that fail to resolve
                    }
                }
            }

            if (!found) {
                println "WARNING: No com.meta.wearable AARs found in any project configuration"
            }
        }
    }

    preBuild.dependsOn stripMetaSdkDuplicates
}
`;

const withDuplicateClassFix = (config) => {
  config = withGradleProperties(config, (config) => {
    const key = 'android.disableCheckDuplicateClasses';
    const existing = config.modResults.findIndex((item) => item.key === key);

    if (existing >= 0) {
      config.modResults[existing].value = 'true';
    } else {
      config.modResults.push({
        type: 'property',
        key,
        value: 'true',
      });
    }

    const minSdkKey = 'android.minSdkVersion';
    const minSdkIdx = config.modResults.findIndex((item) => item.key === minSdkKey);
    if (minSdkIdx >= 0) {
      config.modResults[minSdkIdx].value = '31';
    } else {
      config.modResults.push({
        type: 'property',
        key: minSdkKey,
        value: '31',
      });
    }

    return config;
  });

  config = withAppBuildGradle(config, (config) => {
    let contents = config.modResults.contents;

    if (contents.includes('stripMetaSdkDuplicates')) {
      return config;
    }

    contents += STRIP_TASK_GROOVY;
    config.modResults.contents = contents;
    return config;
  });

  return config;
};

module.exports = withDuplicateClassFix;
