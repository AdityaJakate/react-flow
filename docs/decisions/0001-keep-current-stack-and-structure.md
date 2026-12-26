# 0001: Keep the current stack and folder structure

Date: 26 December 2026. Status: accepted.

## Problem

eqomply's main app uses React 17 and its own folder tree. This site uses React 18, TypeScript and Vite. Should this site be changed to match?

## Options considered

1. **Move to eqomply's React 17 package list and folder tree.** Both projects would look the same to a developer who works on both.
2. **Stay as we are.** The website is grouped into `features/`, `pages/` and `components/ui/`, and the API by feature.

## Decision and why

Stay. The app is already grouped by feature, has tests, and uses newer versions. Moving would mean rewriting code that works and giving up TypeScript, and visitors would gain nothing.

## What it costs

The code is laid out differently from eqomply, so a developer who moves between the two has to learn both layouts.

## When to revisit

If this app is merged into eqomply.
