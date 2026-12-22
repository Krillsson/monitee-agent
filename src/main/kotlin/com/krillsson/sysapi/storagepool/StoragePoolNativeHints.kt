package com.krillsson.sysapi.storagepool

import com.krillsson.sysapi.graphql.domain.StoragePoolInfoUnavailable
import com.krillsson.sysapi.storagepool.btrfs.BtrfsProvider
import com.krillsson.sysapi.storagepool.md.MdProvider
import com.krillsson.sysapi.storagepool.unraid.UnraidProvider
import com.krillsson.sysapi.storagepool.zfs.ZfsProvider
import org.springframework.aot.hint.MemberCategory
import org.springframework.aot.hint.annotation.RegisterReflection
import org.springframework.aot.hint.annotation.RegisterReflectionForBinding
import org.springframework.context.annotation.Configuration

@Configuration(proxyBeanMethods = false)
@RegisterReflectionForBinding(
    StoragePool::class,
    StoragePoolDevice::class,
    StoragePoolScan::class,
    StoragePoolKind::class,
    StoragePoolState::class,
    StoragePoolDeviceRole::class,
    StoragePoolDeviceState::class,
    StoragePoolScanKind::class,
    StoragePoolScanState::class,
    StoragePoolDataSource::class,
    StoragePoolInfoUnavailable::class,
)
class StoragePoolNativeHints

@Configuration(proxyBeanMethods = false)
@RegisterReflection(
    classes = [BtrfsProvider::class, MdProvider::class, UnraidProvider::class, ZfsProvider::class],
    memberCategories = [MemberCategory.INVOKE_DECLARED_CONSTRUCTORS]
)
class StoragePoolConstructorHints
