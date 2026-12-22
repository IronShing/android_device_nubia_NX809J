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

# Variants (same switches as the EvoX tree):
#   NX809J_MINIMAL=true (default) -> MinimalGApps: RR apps + Play Store, GMS Core, GSF only
#   NX809J_MINIMAL=false          -> FullGApps: RR's full Google tier (vendor/gms/gms_full.mk)
#   NX809J_MICROG=true            -> microG, no Google apps
NX809J_MINIMAL ?= true
NX809J_MICROG ?= false
ifeq ($(NX809J_MICROG),true)
WITH_GMS := false
else ifeq ($(NX809J_MINIMAL),true)
WITH_GMS := false
else
WITH_GMS := true
endif

# Inherit common Resurrected Remix configuration
$(call inherit-product, vendor/rr/config/common_full_phone.mk)

ifeq ($(NX809J_MICROG),true)
$(call inherit-product, device/nubia/NX809J/microg.mk)
else ifeq ($(NX809J_MINIMAL),true)
# Play Store + GMS Core + GSF
$(call inherit-product, device/nubia/NX809J/gms_core.mk)
else
# FullGApps: Google Clock has no power-off-alarm sender, keep AOSP DeskClock next to it.
PRODUCT_PACKAGES += DeskClock
endif

# Android Auto: FullGApps only, or opt-in with NX809J_SHIP_AA=true
ifeq ($(NX809J_MICROG)$(NX809J_MINIMAL),falsefalse)
NX809J_SHIP_AA := true
endif
ifeq ($(NX809J_SHIP_AA),true)
$(call inherit-product, device/nubia/NX809J/android_auto.mk)
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/prebuilt/etc/permissions/android.software.contextualsearch.xml:$(TARGET_COPY_OUT_SYSTEM_EXT)/etc/permissions/android.software.contextualsearch.xml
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
