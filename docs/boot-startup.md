# Boot startup control

Missing preference defaults to true. Explicit false is retained. Turning off startup disables the dedicated boot receiver. The receiver checks the preference again before granting URI access and requesting background preparation. The configuration receiver still handles package replacement and explicit requests from supported hosts. Creating the provider or connecting to the framework does not initiate discovery.

Existing update recovery is preserved. Credential-encrypted configuration is only used after unlock; existing device-protected connectivity paths retain their storage behavior. Do not force a reboot or alter user settings merely to validate this option.
