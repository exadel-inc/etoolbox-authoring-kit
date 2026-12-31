<!--
layout: content
title: User-friendly OSGi configs with Exadel Authoring Kit Configurator
navTitle: Configurator
seoTitle: Configurator - Exadel Authoring Kit
order: 6
-->

Configurator is a tool that allows editing OSGi configurations in a user-friendly manner.

<em>Note:</em> As of Exadel Authoring Kit 2.7.2, <em>Configurator</em> is an experimental feature. You need to specially enable it through your own AEM project by adding a configuration file like the following:

Path: `ui.config/src/main/content/jcr_root/apps/your_app/osgiconfig/config/com.exadel.aem.toolkit.core.configurator.services.ConfigChangeListener.xml`
```xml
<?xml version="1.0" encoding="UTF-8"?>
<jcr:root
    xmlns:sling="http://sling.apache.org/jcr/sling/1.0"
    xmlns:jcr="http://www.jcp.org/jcr/1.0"
    jcr:primaryType="sling:OsgiConfig"
    enabled="{Boolean}true"
/>

```

To edit a configuration, navigate to _http://<your AEM address>:4502/etoolbox/config.html/<your configuration PID>_, e.g. `http://localhost:4502/etoolbox/config.html/com.adobe.cq.wcm.core.components.internal.form.FormHandlerImpl`. View and edit the configuration as necessary, then press _Save_. The new config will be applied immediately (the corresponding OSGi component restarts if necessary). Additionally, the config will be stored under `/conf/etoolbox/authoring-kit/configurator` while the config that existed before saving will be preserved for backup. The form shows the values that are active now, which are not necessarily the values stored under `/conf`. The _Save_ button is available only after you change a field. If you just want to reapply the values under `/conf`, see [Applying stored values after a deployment](#applying-stored-values-after-a-deployment).

Now, even after the AEM instance is restarted or recreated (as it goes with AEMaaCS instances), the Toolkit will re-read the stored config from the resource under `/conf/etoolbox/authoring-kit` and re-apply it.

However, if you press the _Reset_ button, the stored config will be erased and the backup config will be reinstalled.

## Configuration node properties

The node at `/conf/etoolbox/authoring-kit/configurator/<pid>` stores the configuration values in the `data` child node and has two control properties:

- `apply` (alias `eak.apply`) — set the property to `true` to request applying the stored values. The value is read as a String and compared without case, so a Boolean `true` from CRX/DE also works; other values are ignored. The Configurator deletes the property after the apply.
- `eak.lastApplied` — a Date property written when an instance applies the stored values. A different value, or a missing property, means that the configuration came from a package or another instance, and the stored values are applied. After a successful apply the property has a new date; after a failure the property is missing.

A direct request applies the stored values without editing `data`:
```
curl -u user:password -F "apply=true" http://localhost:4502/conf/etoolbox/authoring-kit/configurator/<pid>
```
The same request works each time.

## Applying stored values after a deployment

If a deployment, a package, or another edit changes the effective OSGi configuration, the stored values can be applied again with any of the following tools:

| Tool | Action |
|---|---|
| CRX/DE, Composum | Add `apply` = `true` to the PID node, or change a value in `data` |
| POST, curl, MCP server | Send `apply=true` to the PID node |
| Content package | Reinstall the package; see the note below |
| Publish instance | Publish the configuration again (activate it) with any tool |

A content package applies the stored values when it was built on another instance or written by hand without `eak.lastApplied`, and it works also when reinstalled: FileVault writes the package value or removes the missing property, which makes a JCR change. A package built on the same instance where nothing has been applied since the build has no effect when reinstalled, because the node and the package are identical. In that case, set `apply` to `true` (manually, or with a Sling POST request, or otherwise). A package with `mode="merge"` or a filter that covers only `<pid>/data` also works only if `data` differs.

Each repository keeps its own `eak.lastApplied` value. In a cluster with a shared repository, only the instance where a change was made writes the value, and the other instances only apply the stored values. For an `apply` request, any of the instances can write it. Publishing copies the author's value to the publisher, so publishing unchanged values is a real change and applies the stored values on the publisher again. The publisher then writes its own value.

## Publishing and unpublishing configs

If you are satisfied with the change of an OSGi config in an author instance, you can populate it to the publishers by pressing the "Publish" button. It will replicate the config asynchronously. Press "Unpublish" to reset the config on the publishers. You will then be offered to reset it on the author as well.

## Cleaning up configs no longer needed

A common development pattern is to allow editing a config online for the sake of immediate changes, but then "transfer" it to the code base. In this case, it makes sense to tell the Configurator to clean up a config stored under `/conf/etoolbox/authoring-kit` immediately as it sees it and not apply, since the same config is now declared elsewhere in the code. You can do it by setting the property _cleanUp_ in the `com.exadel.aem.toolkit.core.configurator.services.ConfigChangeListener.xml` next to the _enabled_ property. The value of _cleanUp_ is an array of configuration PIDs that you want the Configurator to clean up on sight.

## Access management

By default, the Configurator is available to users who have the privilege to read and write data under `/conf/etoolbox/authoring-kit/configurator`. Usually those are the members of the administrators group. You can loosen this restriction manually. Else, you can grant access to a particular configuration (PID) by specifying it on the node level. A good idea is to provision a "permanent" PID-specific node under `/conf/etoolbox/authoring-kit/configurator` regardless of whether there is currently a custom config for this PID or not. This can be done, e.g., via an Apache Sling Repository Initializer script:
```json
{
    "scripts": [
        "create path (nt:unstructured) /conf/etoolbox(sling:Folder)/authoring-kit(sling:Folder)/configurator(sling:Folder)/com.acme.service.impl.MyServiceImpl",
        "set ACL for noadmin\n allow jcr:read,rep:write,crx:replicate on /conf/etoolbox/authoring-kit/configurator/com.acme.service.impl.MyServiceImpl\n end"
    ]
}
```
In this script, we first provision the node structure that would appear if/when someone saves a custom config for `com.acme.service.impl.MyServiceImpl`. Then we assign privileges for the user _noadmin_. The _jcr:read_ and _rep:write_ privileges on the PID-specific node are both required for normal Configurator access: they allow reading the stored configuration state, saving, and resetting a custom config for this PID. A grant with only _rep:write_ is an incomplete configuration: the user can save in some cases, but cannot see the stored configuration state or use Reset reliably. The _crx:replicate_ privilege is optional. It allows publishing and unpublishing the config.

On Reset, a user with permission to remove the configuration node itself removes the whole node. A config-only user with _jcr:read_ and _rep:write_ on the PID-specific node cannot remove the node, because the parent `/conf/etoolbox/authoring-kit/configurator` folder is not writable for this user. In this case, Reset removes only the stored `data` child and restores the previous configuration values. Delete permission on the parent folder is not required.

## Gotchas

Be careful modifying the configuration `com.exadel.aem.toolkit.core.configurator.services.ConfigChangeListener` with Configurator itself. Since it immediately affects how Configurator works, you may end up locking yourself out of Configurator or causing it to misbehave. If you were unlucky to do so, you need to make sure that the configuration node at `/conf/etoolbox/authoring-kit/configurator/com.exadel.aem.toolkit.core.configurator.services.ConfigChangeListener` is removed (via crx/de or with a content package, etc.).
