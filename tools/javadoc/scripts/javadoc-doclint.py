#!/usr/bin/env python3
"""Print the doclint groups `ant javadoc` lints, as one portable -Xdoclint flag.

The measurement has to run the same checks the build does, or its counts are not
the build's debt. The published javadoc turns the html group off on purpose: the
package docs carry inline SVG diagrams, and a doclint that parses HTML reports
every `svg`, `rect`, `text` and `path` element as an unknown tag (build.xml says
why, next to the javadoc task). A checker that hardcodes `-Xdoclint:all` reports
~100 of those as errors, and errors make the warning count unreliable, so the
groups come out of the build's own `<javadoc>` task.

The flag is rewritten into the absolute form `-Xdoclint:all,-g1,-g2`. The build
writes the short `-Xdoclint:-html`, which JDK 9 and later read as "every group
except html" while JDK 8 reads a bare `-group` as "no groups at all" - on JDK 8
that spelling lints nothing, and a run that lints nothing reports a clean tree.
The absolute form means the same thing on either generator.

Reads the `additionalparam` of every `<javadoc>` task in build.xml (the same
tasks javadoc-scope.py reads the package list from). With no `-Xdoclint` flag
anywhere it prints `-Xdoclint:all`, which is what javadoc applies by default.

  javadoc-doclint.py <build.xml>
"""
import re
import sys
import xml.dom.minidom

# doclint's own group names; anything else in the flag is a name we do not know
# and keep verbatim so an unknown group is never silently dropped.
KNOWN = ('all', 'group', 'reference', 'syntax', 'html', 'missing', 'firstsentence')
DOCLINT = re.compile(r'^-Xdoclint:(.*)$')


def specs(build_xml):
    """Every -Xdoclint value from every <javadoc> task, in document order."""
    doc = xml.dom.minidom.parse(build_xml)
    out = []
    for task in doc.getElementsByTagName('javadoc'):
        for part in (task.getAttribute('additionalparam') or '').split():
            m = DOCLINT.match(part)
            if m:
                out.append(m.group(1))
    return out


def flag(values):
    """One absolute -Xdoclint flag for the groups those specs enable."""
    if not values:
        return '-Xdoclint:all'
    off = []
    for value in values:
        for spec in value.split(','):
            spec = spec.strip()
            if not spec:
                continue
            if spec.startswith('-'):
                name = spec[1:]
                if name not in off:
                    off.append(name)
            elif spec == 'all':
                off = []
    if not off:
        return '-Xdoclint:all'
    return '-Xdoclint:all,' + ','.join('-' + g for g in off)


def main(argv):
    if len(argv) != 1:
        print(__doc__)
        return 2
    print(flag(specs(argv[0])))
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
