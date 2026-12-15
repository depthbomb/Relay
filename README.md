# Relay

An application to automatically rewrite **X/Twitter** and **Instagram** post URLs into ones that work for embedding on
Discord. It runs as a _relatively light[^1]_ tray application with a simple settings UI and can be set to start when you
log in to Windows.

You can choose which embed-fixer host to use for both services from a small pre-defined list and even add your own (See
below).

## Installation

Download the setup from the [latest release](https://github.com/depthbomb/relay/releases/latest) and run it.

## Adding custom hosts

Custom hosts can be added for each service by editing the `custom-hosts.json` file located in
`%APPDATA%\Caprine Logic\Relay`[^2]. After saving, restart Relay to see the new hosts available in the dropdown menus.

[^1]: As light as a JVM application can be

[^2]: Create the file if it doesn't exist
