/*
 * Copyright (c) 2026 jMonkeyEngine
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 * * Redistributions of source code must retain the above copyright
 *   notice, this list of conditions and the following disclaimer.
 *
 * * Redistributions in binary form must reproduce the above copyright
 *   notice, this list of conditions and the following disclaimer in the
 *   documentation and/or other materials provided with the distribution.
 *
 * * Neither the name of 'jMonkeyEngine' nor the names of its contributors
 *   may be used to endorse or promote products derived from this software
 *   without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED
 * TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR
 * PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
 * CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
 * EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 * PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 * PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF
 * LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING
 * NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.jme3.gde.core.sources;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.openide.filesystems.FileObject;
import org.openide.filesystems.URLMapper;

/**
 * Maps a binary jar on a project classpath to the matching sources or javadoc
 * jar bundled with the SDK. The SDK ships those jars in the
 * {@code com.jme3.gde.project.baselibs} and {@code com.jme3.gde.project.libraries}
 * modules (see {@code build.gradle}, tasks {@code copyProjectBaseLibraries} and
 * {@code copyProjectLibraries}), so they can be addressed through
 * {@code nbinst://} URLs without downloading anything.
 */
final class BundledLibraries {

    private static final String BASELIBS_MODULE = "com.jme3.gde.project.baselibs";
    private static final String LIBRARIES_MODULE = "com.jme3.gde.project.libraries";
    private static final String[] MODULES = {BASELIBS_MODULE, LIBRARIES_MODULE};
    private static final String LIBS_FOLDER = "libs";

    private static final Map<String, Optional<FileObject>> ROOT_CACHE = new ConcurrentHashMap<>();

    private BundledLibraries() {
    }

    /**
     * Finds the bundled root for the given binary root, e.g. the
     * {@code -sources.jar} matching a {@code jme3-core-x.y.z-stable.jar}.
     *
     * @param binaryRoot binary root URL, e.g. {@code jar:file:/.../x.jar!/}
     * @param classifier {@code -sources} or {@code -javadoc}
     * @return root of the bundled archive, or {@code null} if none exists
     */
    static FileObject findBundledRoot(URL binaryRoot, String classifier) {
        String jarName = binaryJarName(binaryRoot);
        if (jarName == null) {
            return null;
        }
        String base = jarName.substring(0, jarName.length() - ".jar".length());
        return ROOT_CACHE.computeIfAbsent(base + classifier, key -> resolve(key + ".jar")).orElse(null);
    }

    private static String binaryJarName(URL binaryRoot) {
        String external = binaryRoot.toExternalForm();
        if (!external.startsWith("jar:")) {
            return null;
        }
        String path = external.substring("jar:".length());
        int bang = path.indexOf("!/");
        if (bang >= 0) {
            path = path.substring(0, bang);
        }
        int slash = path.lastIndexOf('/');
        if (slash < 0 || slash == path.length() - 1) {
            return null;
        }
        String name = path.substring(slash + 1);
        if (!name.endsWith(".jar") || name.endsWith("-sources.jar") || name.endsWith("-javadoc.jar")) {
            return null;
        }
        return name;
    }

    private static Optional<FileObject> resolve(String bundledJarName) {
        for (String module : MODULES) {
            try {
                URL root = new URL("jar:nbinst://" + module + "/" + LIBS_FOLDER + "/" + bundledJarName + "!/");
                FileObject fo = URLMapper.findFileObject(root);
                if (fo != null) {
                    return Optional.of(fo);
                }
            } catch (MalformedURLException ex) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }
}
