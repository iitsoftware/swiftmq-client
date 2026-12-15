/*
 * Copyright 2019 IIT Software GmbH
 *
 * IIT Software GmbH licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License. You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package com.swiftmq.mgmt;

import org.dom4j.Document;
import org.dom4j.Element;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class PreConfiguratorTest {
    private static final String CONFIG_WITHOUT_STATIC_ROUTES =
            "<router name=\"router1\" kernelpath=\"./kernel\">" +
                    "<swiftlet name=\"sys$queuemanager\" collect-interval=\"1000\">" +
                    "<queues><queue name=\"q1\" cache-size=\"100\"/></queues>" +
                    "</swiftlet>" +
                    "<swiftlet name=\"sys$routing\" port=\"4001\">" +
                    "<connectors><connector name=\"c1\" hostname=\"localhost\"/></connectors>" +
                    "</swiftlet>" +
                    "</router>";

    private static final String CONFIG_WITH_STATIC_ROUTES =
            "<router name=\"router1\">" +
                    "<swiftlet name=\"sys$routing\" port=\"4001\">" +
                    "<connectors/>" +
                    "<static-routes>" +
                    "<static-route name=\"router2\"/>" +
                    "<static-route name=\"router4\"/>" +
                    "</static-routes>" +
                    "</swiftlet>" +
                    "</router>";

    private static Document parse(String xml) throws Exception {
        return XMLUtilities.createDocument(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static Document apply(String config, String changes) throws Exception {
        return new PreConfigurator(parse(config), parse(changes)).applyChanges();
    }

    private static Element swiftlet(Document doc, String name) {
        for (Element e : doc.getRootElement().elements("swiftlet")) {
            if (name.equals(e.attributeValue("name")))
                return e;
        }
        fail("Swiftlet '" + name + "' not found");
        return null;
    }

    private static Element singleStaticRoutes(Document doc) {
        Element routing = swiftlet(doc, "sys$routing");
        List<Element> lists = routing.elements("static-routes");
        assertEquals(1, lists.size(), "exactly one static-routes list expected: " + routing.asXML());
        assertTrue(routing.elements("static-route").isEmpty(), "no static-route directly under swiftlet: " + routing.asXML());
        return lists.get(0);
    }

    private static List<String> names(Element list) {
        return list.elements().stream().map(e -> e.attributeValue("name")).collect(Collectors.toList());
    }

    private static int countElements(Element e) {
        int n = 1;
        for (Element child : e.elements())
            n += countElements(child);
        return n;
    }

    @Test
    public void addToMissingListCreatesList() throws Exception {
        Document result = apply(CONFIG_WITHOUT_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes>" +
                        "<static-route _op=\"add\" name=\"router3\"/>" +
                        "</static-routes></swiftlet></router>");
        Element list = singleStaticRoutes(result);
        assertEquals(List.of("router3"), names(list));
        Element entry = list.element("static-route");
        assertNull(entry.attribute("_op"));
        assertEquals(1, entry.attributeCount());
        assertEquals(0, list.attributeCount());
    }

    @Test
    public void clearAndAddOnMissingListCreatesList() throws Exception {
        Document result = apply(CONFIG_WITHOUT_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes _op=\"clear\">" +
                        "<static-route _op=\"add\" name=\"r1\"/>" +
                        "</static-routes></swiftlet></router>");
        Element list = singleStaticRoutes(result);
        assertEquals(List.of("r1"), names(list));
        assertNull(list.attribute("_op"));
        assertNull(list.element("static-route").attribute("_op"));
    }

    @Test
    public void nestedMissingListsAreCreated() throws Exception {
        Document result = apply(CONFIG_WITHOUT_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><outer><inner>" +
                        "<item _op=\"add\" name=\"x\"/>" +
                        "</inner></outer></swiftlet></router>");
        Element routing = swiftlet(result, "sys$routing");
        assertEquals(1, routing.elements("outer").size());
        Element inner = routing.element("outer").element("inner");
        assertNotNull(inner);
        assertEquals(List.of("x"), names(inner));
        assertTrue(routing.elements("item").isEmpty());
        assertTrue(routing.element("outer").elements("item").isEmpty());
    }

    @Test
    public void addListWorkaroundOnMissingListStillWorks() throws Exception {
        Document result = apply(CONFIG_WITHOUT_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes _op=\"add\">" +
                        "<static-route name=\"r1\"/>" +
                        "</static-routes></swiftlet></router>");
        Element list = singleStaticRoutes(result);
        assertEquals(List.of("r1"), names(list));
        assertNull(list.attribute("_op"));
    }

    @Test
    public void addToExistingListAppends() throws Exception {
        Document result = apply(CONFIG_WITH_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes>" +
                        "<static-route _op=\"add\" name=\"router3\"/>" +
                        "</static-routes></swiftlet></router>");
        assertEquals(List.of("router2", "router4", "router3"), names(singleStaticRoutes(result)));
    }

    @Test
    public void addExistingEntryIsNotDuplicated() throws Exception {
        Document result = apply(CONFIG_WITH_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes>" +
                        "<static-route _op=\"add\" name=\"router2\"/>" +
                        "</static-routes></swiftlet></router>");
        assertEquals(List.of("router2", "router4"), names(singleStaticRoutes(result)));
    }

    @Test
    public void clearAndAddOnExistingListReplacesEntries() throws Exception {
        Document result = apply(CONFIG_WITH_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes _op=\"clear\">" +
                        "<static-route _op=\"add\" name=\"r1\"/>" +
                        "</static-routes></swiftlet></router>");
        assertEquals(List.of("r1"), names(singleStaticRoutes(result)));
    }

    @Test
    public void removeExistingEntry() throws Exception {
        Document result = apply(CONFIG_WITH_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes>" +
                        "<static-route _op=\"remove\" name=\"router2\"/>" +
                        "</static-routes></swiftlet></router>");
        assertEquals(List.of("router4"), names(singleStaticRoutes(result)));
    }

    @Test
    public void replaceExistingEntry() throws Exception {
        Document result = apply(CONFIG_WITH_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\"><static-routes>" +
                        "<static-route _op=\"replace\" name=\"router2\" foo=\"bar\"/>" +
                        "</static-routes></swiftlet></router>");
        Element list = singleStaticRoutes(result);
        assertEquals(2, list.elements().size());
        Element replaced = list.elements().stream()
                .filter(e -> "router2".equals(e.attributeValue("name"))).findFirst().orElseThrow();
        assertEquals("bar", replaced.attributeValue("foo"));
        assertNull(replaced.attribute("_op"));
    }

    @Test
    public void missingListCreationHasNoOtherSideEffects() throws Exception {
        Document before = parse(CONFIG_WITHOUT_STATIC_ROUTES);
        String queueManagerBefore = swiftlet(before, "sys$queuemanager").asXML();
        String connectorsBefore = swiftlet(before, "sys$routing").element("connectors").asXML();
        int elementsBefore = countElements(before.getRootElement());

        Document result = apply(CONFIG_WITHOUT_STATIC_ROUTES,
                "<router><swiftlet name=\"sys$routing\" route-timeout=\"5000\"><static-routes>" +
                        "<static-route _op=\"add\" name=\"router3\"/>" +
                        "</static-routes></swiftlet></router>");

        Element root = result.getRootElement();
        assertEquals("router1", root.attributeValue("name"));
        assertEquals("./kernel", root.attributeValue("kernelpath"));
        assertEquals(2, root.attributeCount());
        assertEquals(2, root.elements().size());
        assertEquals(queueManagerBefore, swiftlet(result, "sys$queuemanager").asXML());

        Element routing = swiftlet(result, "sys$routing");
        assertEquals("4001", routing.attributeValue("port"));
        assertEquals("5000", routing.attributeValue("route-timeout"));
        assertEquals(3, routing.attributeCount());
        assertEquals(List.of("connectors", "static-routes"),
                routing.elements().stream().map(Element::getName).collect(Collectors.toList()));
        assertEquals(connectorsBefore, routing.element("connectors").asXML());

        // Only the static-routes list and its single entry are new
        assertEquals(elementsBefore + 2, countElements(root));
    }
}
