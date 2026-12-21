/*
 *     Copyright (C) 2019  Filippo Scognamiglio
 *
 *     This program is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     This program is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

#include "framebufferrenderer.h"
#include "es3utils.h"
#include "../../log.h"

namespace libretrodroid {

FramebufferRenderer::FramebufferRenderer(
    unsigned width,
    unsigned height,
    bool depth,
    bool stencil,
    ShaderManager::Chain shaders
) {
    this->depth = depth;
    this->stencil = stencil;
    this->width = width;
    this->height = height;
    this->shaders = std::move(shaders);

    initializeBuffers();
}

void FramebufferRenderer::onNewFrame(const void *data, unsigned width, unsigned height, size_t pitch) {
    Renderer::onNewFrame(data, width, height, pitch);

    // Nostalgia (run 49) HW-render patch C: upstream sized this
    // framebuffer from the core's base geometry, but HW cores such
    // as SwanStation render at their own display resolution, so the
    // picture was cropped. Follow the actual frame size delivered
    // here. The frame the core just rendered lives in the old
    // attachments, so a resize costs one black frame; the next
    // frame renders into the resized framebuffer.
    if (width > 0 && height > 0 &&
        (width != this->width || height != this->height) &&
        !(width == failedWidth && height == failedHeight)) {
        if (resizeFramebufferInPlace(width, height)) {
            this->width = width;
            this->height = height;
            try {
                framebuffers = ES3Utils::buildShaderPasses(width, height, shaders);
            } catch (...) {
                LOGE("Error while rebuilding shader passes at %u x %u", width, height);
            }
            isDirty = false;
            return;
        }
        failedWidth = width;
        failedHeight = height;
        LOGE("Framebuffer resize to %u x %u rejected; keeping %u x %u",
             width, height, this->width, this->height);
    }

    if (isDirty) {
        initializeBuffers();
        isDirty = false;
    }
}

bool FramebufferRenderer::resizeFramebufferInPlace(unsigned int width, unsigned int height) {
    GLint maxTextureSize = 0;
    glGetIntegerv(GL_MAX_TEXTURE_SIZE, &maxTextureSize);
    GLint maxRenderbufferSize = 0;
    glGetIntegerv(GL_MAX_RENDERBUFFER_SIZE, &maxRenderbufferSize);
    if ((maxTextureSize > 0 && (width > (unsigned int) maxTextureSize ||
                                height > (unsigned int) maxTextureSize)) ||
        (maxRenderbufferSize > 0 && (width > (unsigned int) maxRenderbufferSize ||
                                     height > (unsigned int) maxRenderbufferSize))) {
        return false;
    }

    // Keep the framebuffer name stable: cores may cache the id from
    // get_current_framebuffer. Only the attachments are reallocated.
    glBindFramebuffer(GL_FRAMEBUFFER, framebuffer->framebuffer);

    unsigned int newTexture = 0;
    glGenTextures(1, &newTexture);
    glBindTexture(GL_TEXTURE_2D, newTexture);
    glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, width, height);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER,
                    shaders.linearTexture ? GL_LINEAR : GL_NEAREST);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER,
                    shaders.linearTexture ? GL_LINEAR : GL_NEAREST);
    glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                           GL_TEXTURE_2D, newTexture, 0);

    if (depth && framebuffer->depth.has_value()) {
        glBindRenderbuffer(GL_RENDERBUFFER, framebuffer->depth.value());
        glRenderbufferStorage(
            GL_RENDERBUFFER,
            stencil ? GL_DEPTH24_STENCIL8 : GL_DEPTH_COMPONENT16,
            width,
            height
        );
        glFramebufferRenderbuffer(
            GL_FRAMEBUFFER,
            stencil ? GL_DEPTH_STENCIL_ATTACHMENT : GL_DEPTH_ATTACHMENT,
            GL_RENDERBUFFER,
            framebuffer->depth.value()
        );
    }

    bool complete = glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE &&
                    glGetError() == GL_NO_ERROR;

    glBindTexture(GL_TEXTURE_2D, 0);
    glBindRenderbuffer(GL_RENDERBUFFER, 0);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);

    if (!complete) {
        // Best effort: restore the previous size so the framebuffer
        // the core renders into stays usable.
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer->framebuffer);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                               GL_TEXTURE_2D, framebuffer->texture, 0);
        if (depth && framebuffer->depth.has_value()) {
            glBindRenderbuffer(GL_RENDERBUFFER, framebuffer->depth.value());
            glRenderbufferStorage(
                GL_RENDERBUFFER,
                stencil ? GL_DEPTH24_STENCIL8 : GL_DEPTH_COMPONENT16,
                this->width,
                this->height
            );
            glFramebufferRenderbuffer(
                GL_FRAMEBUFFER,
                stencil ? GL_DEPTH_STENCIL_ATTACHMENT : GL_DEPTH_ATTACHMENT,
                GL_RENDERBUFFER,
                framebuffer->depth.value()
            );
            glBindRenderbuffer(GL_RENDERBUFFER, 0);
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        glDeleteTextures(1, &newTexture);
        return false;
    }

    glDeleteTextures(1, &framebuffer->texture);
    framebuffer->texture = newTexture;
    framebuffer->width = width;
    framebuffer->height = height;
    return true;
}

void FramebufferRenderer::initializeBuffers() {
    // Nostalgia (run 49): build the replacement before deleting the
    // old framebuffer, and keep the old one if creation fails, so
    // get_current_framebuffer never hands out a dead id.
    try {
        auto newFramebuffers = ES3Utils::buildShaderPasses(width, height, shaders);
        auto newFramebuffer = ES3Utils::createFramebuffer(
            width,
            height,
            shaders.linearTexture,
            false,
            depth,
            stencil
        );
        framebuffers = std::move(newFramebuffers);
        ES3Utils::deleteFramebuffer(std::move(framebuffer));
        framebuffer = std::move(newFramebuffer);
    } catch (...) {
        failedWidth = width;
        failedHeight = height;
        LOGE("Error while initializing framebuffer at %u x %u; keeping previous",
             width, height);
    }
}

uintptr_t FramebufferRenderer::getTexture() {
    return framebuffer->texture;
}

uintptr_t FramebufferRenderer::getFramebuffer() {
    return framebuffer->framebuffer;
}

void FramebufferRenderer::setPixelFormat(int pixelFormat) {
    // TODO... Here we should handle 32bit framebuffers.
}

void FramebufferRenderer::updateRenderedResolution(unsigned int width, unsigned int height) {
    if (this->width != width || this->height != height) {
        this->width = width;
        this->height = height;
        isDirty = true;
    }
}

bool FramebufferRenderer::rendersInVideoCallback() {
    return true;
}

void FramebufferRenderer::setShaders(ShaderManager::Chain shaders) {
    if (shaders != this->shaders) {
        this->shaders = shaders;
        isDirty = true;
    }
}

Renderer::PassData FramebufferRenderer::getPassData(unsigned int layer) {
    PassData result;

    if (layer >= 0 && layer < framebuffers->size()) {
        result.framebuffer = framebuffers->at(layer)->framebuffer;
        result.width = framebuffers->at(layer)->width;
        result.height = framebuffers->at(layer)->height;
    }

    if (layer > 0 && layer < framebuffers->size() + 1) {
        result.texture = framebuffers->at(layer - 1)->texture;
    }

    return result;
}

} //namespace libretrodroid
