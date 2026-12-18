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
package com.jme3.gde.templates.shared;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Access to the versions (Java, Gradle, jMonkeyEngine) that generated projects
 * should use. The values come from version.properties, which is filtered at
 * build time from gradle.properties, so updating a version only requires
 * changing gradle.properties.
 */
public final class TemplateVersions {

    private static final Logger logger = Logger.getLogger(TemplateVersions.class.getName());

    private static final Properties props = new Properties();

    static {
        try (InputStream in = TemplateVersions.class.getResourceAsStream("/com/jme3/gde/templates/version.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException ex) {
            logger.log(Level.WARNING, "Failed to load template version.properties", ex);
        }
    }

    private TemplateVersions() {
    }

    public static String getJavaVersion() {
        return props.getProperty("javaVersion", "25");
    }

    public static String getGradleVersion() {
        return props.getProperty("gradleVersion", "9.2.1");
    }

    public static String getJmeVersion() {
        return props.getProperty("jmeVersion", "3.10.0-stable");
    }

    /**
     * jme3-testdata does not follow the regular jme version scheme, it has its
     * own tag (see jmeTestDataTag in gradle.properties).
     */
    public static String getJmeTestDataTag() {
        return props.getProperty("jmeTestDataTag", "2026-10-31-3");
    }
}
