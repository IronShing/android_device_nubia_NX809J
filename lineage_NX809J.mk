#
# Copyright (C) 2025 The LineageOS Project
#
# SPDX-License-Identifier: Apache-2.0
#
# Resurrected Remix (rr-17.0) product for the RedMagic 11 Pro (NX809J).
# RR's envsetup accepts lineage_* and rr_* names and `brunch NX809J` lunches
# lineage_NX809J, so the product keeps the lineage_ name.

$(call inherit-product, $(SRC_TARGET_DIR)/product/core_64_bit_only.mk)
$(call inherit-product, $(SRC_TARGET_DIR)/product/full_base_telephony.mk)

# Inherit from NX809J device
$(call inherit-product, device/nubia/NX809J/device.mk)

# Google apps: suppress RR's full Google tier (vendor/gms/gms_full.mk) and add back
# only Play Store + GMS Core + GSF via gms_core.mk below.
WITH_GMS := false

# Inherit common Resurrected Remix configuration
$(call inherit-product, vendor/rr/config/common_full_phone.mk)

# Play Store + GMS Core + GSF
$(call inherit-product, device/nubia/NX809J/gms_core.mk)

# Android Auto: opt-in, NX809J_SHIP_AA=true
ifeq ($(NX809J_SHIP_AA),true)
$(call inherit-product, device/nubia/NX809J/android_auto.mk)
endif

# Power-off alarm client (see evolution_NX809J.mk for the background)
PRODUCT_PACKAGES += \
    PowerOffAlarm
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/PowerOffAlarm/etc/default-permissions-poweroffalarm.xml:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/default-permissions/default-permissions-poweroffalarm.xml

# Device identifiers
PRODUCT_NAME := lineage_NX809J
PRODUCT_DEVICE := NX809J
PRODUCT_BRAND := nubia
PRODUCT_MODEL := NX809J
PRODUCT_MANUFACTURER := nubia
PRODUCT_SYSTEM_NAME := NX809J

PRODUCT_GMS_CLIENTID_BASE := android-zte

BUILD_FINGERPRINT := nubia/NX809J/NX809J:16/BP2A.250605.031.A3/V11.0.16:user/release-keys

# We ship the stock NubiaCamera, not Aperture.
PRODUCT_PACKAGES := $(filter-out Aperture ApertureLensLauncher, $(PRODUCT_PACKAGES))
